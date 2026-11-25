package pe.devfest.scam.visual.support;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import io.a2a.A2A;
import io.a2a.client.Client;
import io.a2a.client.TaskEvent;
import io.a2a.client.TaskUpdateEvent;
import io.a2a.client.config.ClientConfig;
import io.a2a.client.transport.jsonrpc.JSONRPCTransport;
import io.a2a.client.transport.jsonrpc.JSONRPCTransportConfigBuilder;
import io.a2a.spec.AgentCard;
import io.a2a.spec.Message;
import io.a2a.spec.Part;
import io.a2a.spec.Task;
import io.a2a.spec.TextPart;

/** Cliente A2A real (SDK oficial) para probar el servidor del agente por HTTP, tal como lo hace app-core. */
public final class A2aTestClient {

    private A2aTestClient() {
    }

    public static AgentCard card(String baseUrl) throws Exception {
        return A2A.getAgentCard(baseUrl);
    }

    public static Task send(String baseUrl, List<Part<?>> parts) throws Exception {
        AgentCard card = A2A.getAgentCard(baseUrl);
        CompletableFuture<Task> done = new CompletableFuture<>();
        Task[] latest = new Task[1];
        Client client = Client.builder(card)
                .clientConfig(new ClientConfig.Builder().setStreaming(true).build())
                .withTransport(JSONRPCTransport.class, new JSONRPCTransportConfigBuilder())
                .addConsumer((event, c) -> {
                    Task t = event instanceof TaskEvent te ? te.getTask() : event instanceof TaskUpdateEvent tu ? tu.getTask() : null;
                    if (t != null) {
                        latest[0] = t;
                    }
                    if (t != null && t.getStatus().state().isFinal()) {
                        // El SDK puede entregar el estado final antes que el evento del artefacto: breve gracia.
                        if (t.getStatus().state() == io.a2a.spec.TaskState.COMPLETED && (t.getArtifacts() == null || t.getArtifacts().isEmpty())) {
                            CompletableFuture.delayedExecutor(1500, TimeUnit.MILLISECONDS).execute(() -> done.complete(latest[0]));
                        } else {
                            done.complete(t);
                        }
                    }
                })
                .streamingErrorHandler(done::completeExceptionally)
                .build();
        try {
            client.sendMessage(new Message.Builder().role(Message.Role.USER).parts(parts).messageId(UUID.randomUUID().toString()).build());
            return done.get(60, TimeUnit.SECONDS);
        } finally {
            client.close();
        }
    }

    public static String artifactText(Task task) {
        return task.getArtifacts().get(0).parts().stream().filter(p -> p instanceof TextPart).map(p -> ((TextPart) p).getText()).findFirst().orElseThrow();
    }

    public static String statusText(Task task) {
        Message m = task.getStatus().message();
        return m == null ? "" : m.getParts().stream().filter(p -> p instanceof TextPart).map(p -> ((TextPart) p).getText()).findFirst().orElse("");
    }
}
