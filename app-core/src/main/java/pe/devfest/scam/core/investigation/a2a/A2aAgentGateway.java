package pe.devfest.scam.core.investigation.a2a;

import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.TimeoutException;
import java.util.function.BiConsumer;


import io.a2a.A2A;
import io.a2a.client.Client;
import io.a2a.client.ClientEvent;
import io.a2a.client.MessageEvent;
import io.a2a.client.TaskEvent;
import io.a2a.client.TaskUpdateEvent;
import io.a2a.client.config.ClientConfig;
import io.a2a.client.transport.jsonrpc.JSONRPCTransport;
import io.a2a.client.transport.jsonrpc.JSONRPCTransportConfigBuilder;
import io.a2a.spec.AgentCard;
import io.a2a.spec.AgentSkill;
import io.a2a.spec.FilePart;
import io.a2a.spec.FileWithBytes;
import io.a2a.spec.Message;
import io.a2a.spec.Part;
import io.a2a.spec.Task;
import io.a2a.spec.TaskState;
import io.a2a.spec.TaskStatusUpdateEvent;
import io.a2a.spec.TextPart;
import pe.devfest.scam.contracts.AgentIds;
import pe.devfest.scam.contracts.AuditRequest;
import pe.devfest.scam.contracts.AuditResponse;
import pe.devfest.scam.contracts.InvestigationRequest;
import pe.devfest.scam.contracts.InvestigationResponse;
import pe.devfest.scam.contracts.Json;
import pe.devfest.scam.contracts.VisualResponse;
import pe.devfest.scam.contracts.VisualRequest;
import pe.devfest.scam.core.common.model.LogSanitizer;
import pe.devfest.scam.core.config.ScamConfig;
import pe.devfest.scam.core.investigation.service.AgentGateway;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Adaptador A2A real: descubre agentes por su Agent Card (/.well-known/agent-card.json), abre un cliente
 * JSON-RPC con streaming y traduce el ciclo de vida de la tarea remota a observaciones del coordinador.
 */
@Component
public class A2aAgentGateway implements AgentGateway {

    private static final Logger LOG = LoggerFactory.getLogger(A2aAgentGateway.class);
    private static final long ARTIFACT_GRACE_MS = 2000;

    private final ScamConfig config;

    @Autowired
    public A2aAgentGateway(ScamConfig config) {
        this.config = config;
    }

    @Override
    public List<AgentStatus> discover() {
        List<AgentStatus> out = new ArrayList<>();
        out.add(statusOf(AgentIds.VISUAL, config.agents().visualUrl()));
        out.add(statusOf(AgentIds.INVESTIGATOR, config.agents().investigatorUrl()));
        out.add(statusOf(AgentIds.AUDITOR, config.agents().auditorUrl()));
        return out;
    }

    @Override
    public VisualResponse extract(AgentCall call, VisualRequest request, byte[] image) {
        List<Part<?>> parts = new ArrayList<>();
        parts.add(new TextPart(Json.write(request)));
        if (image != null) {
            parts.add(new FilePart(new FileWithBytes(request.mimeType(), request.fileName(), Base64.getEncoder().encodeToString(image))));
        }
        return Json.read(run(AgentIds.VISUAL, config.agents().visualUrl(), parts, call), VisualResponse.class);
    }

    @Override
    public InvestigationResponse investigate(AgentCall call, InvestigationRequest request) {
        String json = run(AgentIds.INVESTIGATOR, config.agents().investigatorUrl(), List.of(new TextPart(Json.write(request))), call);
        return Json.read(json, InvestigationResponse.class);
    }

    @Override
    public AuditResponse audit(AgentCall call, AuditRequest request) {
        String json = run(AgentIds.AUDITOR, config.agents().auditorUrl(), List.of(new TextPart(Json.write(request))), call);
        return Json.read(json, AuditResponse.class);
    }

    // ------------------------------------------------------------------ internals

    private AgentStatus statusOf(String agentId, String url) {
        try {
            AgentCard card = fetchCard(url);
            List<String> skills = card.skills() == null ? List.of() : card.skills().stream().map(AgentSkill::id).toList();
            return new AgentStatus(agentId, card.name(), url, true, card.description(), skills, card.protocolVersion(), null);
        } catch (RuntimeException e) {
            return new AgentStatus(agentId, agentId, url, false, null, List.of(), null, LogSanitizer.safe(rootMessage(e)));
        }
    }

    private AgentCard fetchCard(String url) {
        // El SDK localiza su cliente HTTP con ServiceLoader: el hilo asincrono debe usar el mismo cargador de clases que el llamador
        // (en el jar ejecutable de Spring Boot, el del common pool no ve las librerias anidadas).
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        CompletableFuture<AgentCard> f = CompletableFuture.supplyAsync(() -> {
            Thread self = Thread.currentThread();
            ClassLoader previous = self.getContextClassLoader();
            self.setContextClassLoader(loader);
            try {
                return A2A.getAgentCard(url);
            } catch (Exception e) {
                throw new IllegalStateException(rootMessage(e), e);
            } finally {
                self.setContextClassLoader(previous);
            }
        });
        try {
            return f.get(config.agents().cardTimeoutSeconds(), TimeUnit.SECONDS);
        } catch (TimeoutException e) {
            f.cancel(true);
            throw new AgentUnavailableException("La Agent Card de " + url + " no respondio a tiempo", e);
        } catch (ExecutionException e) {
            throw new AgentUnavailableException("No se pudo obtener la Agent Card de " + url + ": " + rootMessage(e), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AgentUnavailableException("Descubrimiento interrumpido", e);
        }
    }

    /** Envia el mensaje, espera el estado final de la tarea y devuelve el texto de su primer artefacto. */
    private String run(String agentId, String url, List<Part<?>> parts, AgentCall call) {
        AgentCard card = fetchCard(url);
        CompletableFuture<Task> done = new CompletableFuture<>();
        AtomicReference<Task> latest = new AtomicReference<>();
        BiConsumer<ClientEvent, AgentCard> consumer = (event, c) -> {
            Task task = null;
            String detail = null;
            if (event instanceof TaskEvent te) {
                task = te.getTask();
            } else if (event instanceof TaskUpdateEvent tue) {
                task = tue.getTask();
                detail = reactStepOf(tue);
            } else if (event instanceof MessageEvent) {
                done.completeExceptionally(new AgentTaskFailedException("El agente respondio con un mensaje en lugar de una tarea"));
            }
            if (task != null) {
                String state = task.getStatus().state().name();
                call.observer().accept(new TaskObservation(agentId, task.getId(), task.getContextId(), state, detail));
                latest.set(task);
                if (task.getStatus().state().isFinal()) {
                    boolean noArtifact = task.getStatus().state() == TaskState.COMPLETED
                            && (task.getArtifacts() == null || task.getArtifacts().isEmpty());
                    if (noArtifact) {
                        // El SDK puede entregar el estado final ANTES que el evento del artefacto: se concede una breve gracia.
                        CompletableFuture.delayedExecutor(ARTIFACT_GRACE_MS, TimeUnit.MILLISECONDS).execute(() -> done.complete(latest.get()));
                    } else {
                        done.complete(task);
                    }
                }
            }
        };
        Client client = null;
        try {
            client = Client.builder(card)
                    .clientConfig(new ClientConfig.Builder().setStreaming(true).build())
                    .withTransport(JSONRPCTransport.class, new JSONRPCTransportConfigBuilder())
                    .addConsumer(consumer)
                    .streamingErrorHandler(done::completeExceptionally)
                    .build();
            Message message = new Message.Builder()
                    .role(Message.Role.USER)
                    .parts(parts)
                    .messageId(UUID.randomUUID().toString())
                    .metadata(Map.of(AgentIds.META_CORRELATION, call.correlationId()))
                    .build();
            client.sendMessage(message);
            Task task = done.get(config.agents().taskTimeoutSeconds(), TimeUnit.SECONDS);
            return resultText(agentId, task);
        } catch (TimeoutException e) {
            throw new AgentUnavailableException("El agente " + agentId + " no termino la tarea a tiempo", e);
        } catch (ExecutionException e) {
            Throwable cause = e.getCause() == null ? e : e.getCause();
            if (cause instanceof AgentTaskFailedException failed) {
                throw failed;
            }
            throw new AgentUnavailableException("Fallo la comunicacion A2A con " + agentId + ": " + rootMessage(cause), cause);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AgentUnavailableException("Comunicacion interrumpida con " + agentId, e);
        } catch (AgentTaskFailedException | AgentUnavailableException e) {
            throw e;
        } catch (Exception e) {
            throw new AgentUnavailableException("No se pudo contactar al agente " + agentId + ": " + rootMessage(e), e);
        } finally {
            if (client != null) {
                try {
                    client.close();
                } catch (RuntimeException e) {
                    LOG.debug("Error al cerrar el cliente A2A", e);
                }
            }
        }
    }

    /** Un estado intermedio A2A con metadato kind=react-step transporta un paso ReAct (JSON de ReactStep) del agente remoto. */
    private static String reactStepOf(TaskUpdateEvent event) {
        if (event.getUpdateEvent() instanceof TaskStatusUpdateEvent update && update.getStatus().message() != null) {
            Message m = update.getStatus().message();
            if (m.getMetadata() != null && "react-step".equals(m.getMetadata().get("kind")) && m.getParts() != null) {
                for (Part<?> p : m.getParts()) {
                    if (p instanceof TextPart t) {
                        return t.getText();
                    }
                }
            }
        }
        return null;
    }

    private String resultText(String agentId, Task task) {
        switch (task.getStatus().state()) {
            case COMPLETED -> {
                if (task.getArtifacts() != null) {
                    for (var artifact : task.getArtifacts()) {
                        for (Part<?> part : artifact.parts()) {
                            if (part instanceof TextPart t && t.getText() != null && !t.getText().isBlank()) {
                                return t.getText();
                            }
                        }
                    }
                }
                throw new AgentTaskFailedException("El agente " + agentId + " termino sin devolver un artefacto");
            }
            default -> {
                String detail = "";
                if (task.getStatus().message() != null && task.getStatus().message().getParts() != null) {
                    for (Part<?> p : task.getStatus().message().getParts()) {
                        if (p instanceof TextPart t) {
                            detail = t.getText();
                        }
                    }
                }
                throw new AgentTaskFailedException("La tarea de " + agentId + " termino en estado "
                        + task.getStatus().state() + (detail.isBlank() ? "" : ": " + detail));
            }
        }
    }

    private static String rootMessage(Throwable t) {
        Throwable r = t;
        while (r.getCause() != null && r.getCause() != r) {
            r = r.getCause();
        }
        return r.getMessage() == null ? r.getClass().getSimpleName() : r.getMessage();
    }
}
