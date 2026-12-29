package pe.devfest.scam.core.investigation.service.impl;

import java.time.Clock;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.function.Supplier;


import pe.devfest.scam.contracts.AgentIds;
import pe.devfest.scam.contracts.AuditRequest;
import pe.devfest.scam.contracts.AuditResponse;
import pe.devfest.scam.contracts.AuditVerdict;
import pe.devfest.scam.contracts.ClaimToInvestigate;
import pe.devfest.scam.contracts.Contradiction;
import pe.devfest.scam.contracts.ExtractedClaim;
import pe.devfest.scam.contracts.FindingDto;
import pe.devfest.scam.contracts.InvestigationRequest;
import pe.devfest.scam.contracts.InvestigationResponse;
import pe.devfest.scam.contracts.Json;
import pe.devfest.scam.contracts.ReactStep;
import pe.devfest.scam.contracts.RiskLevel;
import pe.devfest.scam.contracts.VerificationRequestItem;
import pe.devfest.scam.contracts.VisualResponse;
import pe.devfest.scam.contracts.VisualRequest;
import pe.devfest.scam.core.casefile.model.CaseStatus;
import pe.devfest.scam.core.casefile.service.CaseFileService;
import pe.devfest.scam.core.common.model.DomainException;
import pe.devfest.scam.core.common.model.Ids;
import pe.devfest.scam.core.common.model.LogSanitizer;
import pe.devfest.scam.core.config.InvestigationConfig;
import pe.devfest.scam.core.config.ScamConfig;
import pe.devfest.scam.core.investigation.model.RunOptions;
import pe.devfest.scam.core.evidence.model.Evidence;
import pe.devfest.scam.core.evidence.model.ExtractionStatus;
import pe.devfest.scam.core.evidence.service.EvidenceService;
import pe.devfest.scam.core.investigation.model.AgentTask;
import pe.devfest.scam.core.investigation.model.EventType;
import pe.devfest.scam.core.investigation.model.Finding;
import pe.devfest.scam.core.investigation.model.Investigation;
import pe.devfest.scam.core.investigation.model.InvestigationStatus;
import pe.devfest.scam.core.investigation.model.TaskKind;
import pe.devfest.scam.core.investigation.repository.AgentTaskRepository;
import pe.devfest.scam.core.investigation.repository.FindingRepository;
import pe.devfest.scam.core.investigation.repository.InvestigationRepository;
import pe.devfest.scam.core.investigation.service.AgentGateway;
import pe.devfest.scam.core.investigation.service.AgentGateway.AgentCall;
import pe.devfest.scam.core.investigation.service.AgentGateway.AgentTaskFailedException;
import pe.devfest.scam.core.investigation.service.AgentGateway.AgentUnavailableException;
import pe.devfest.scam.core.investigation.service.EventPublisher;
import pe.devfest.scam.core.investigation.service.InvestigationCoordinator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

/**
 * Coordinador determinista: delega por A2A, aplica reintentos y limites de rondas, conserva resultados parciales
 * y nunca inventa un resultado cuando un agente falla.
 */
@Component
public class InvestigationCoordinatorImpl implements InvestigationCoordinator {

    private static final Logger LOG = LoggerFactory.getLogger(InvestigationCoordinatorImpl.class);

    private final CaseFileService cases;
    private final EvidenceService evidence;
    private final InvestigationRepository investigations;
    private final AgentTaskRepository taskRepository;
    private final FindingRepository findings;
    private final AgentGateway gateway;
    private final EventPublisher events;
    private final ScamConfig config;
    private final InvestigationConfig defaults;
    private final Clock clock;
    private final ExecutorService executor;
    private final Set<String> running = ConcurrentHashMap.newKeySet();

    @Autowired
    public InvestigationCoordinatorImpl(CaseFileService cases, EvidenceService evidence, InvestigationRepository investigations,
            AgentTaskRepository taskRepository, FindingRepository findings, AgentGateway gateway, EventPublisher events,
            ScamConfig config, InvestigationConfig defaults, Clock clock, @Qualifier("investigationExecutor") ExecutorService executor) {
        this.cases = cases;
        this.evidence = evidence;
        this.investigations = investigations;
        this.taskRepository = taskRepository;
        this.findings = findings;
        this.gateway = gateway;
        this.events = events;
        this.config = config;
        this.defaults = defaults;
        this.clock = clock;
        this.executor = executor;
    }

    // ------------------------------------------------------------------ API

    @Override
    public Investigation start(String caseId, String trigger, RunOptions requested) {
        RunOptions options = requested.resolved(defaults.audit(), RunOptions.parseSources(defaults.sources()));
        cases.get(caseId);
        List<Evidence> evs = evidence.list(caseId);
        if (evs.isEmpty()) {
            throw DomainException.invalid("Agrega al menos una evidencia antes de investigar.");
        }
        if (!running.add(caseId)) {
            throw DomainException.conflict("Ya hay una investigación en curso para este caso.");
        }
        try {
            Investigation inv = investigations.save(Investigation.start(Ids.newId(), caseId, trigger, clock.instant()));
            cases.changeStatus(caseId, CaseStatus.INVESTIGATING, "Investigación en curso");
            events.publish(caseId, inv.id(), EventType.INVESTIGATION_STARTED, inv.id(), "coordinator",
                    "Investigación iniciada (" + trigger + ") con " + evs.size() + " evidencia(s).",
                    Map.of("evidences", evs.size(), "audit", options.audit(), "sources", options.sources().name(),
                            "transports", Map.of(AgentIds.VISUAL, gateway.transportOf(AgentIds.VISUAL), AgentIds.INVESTIGATOR,
                                    gateway.transportOf(AgentIds.INVESTIGATOR), AgentIds.AUDITOR, gateway.transportOf(AgentIds.AUDITOR))));
            executor.submit(() -> runSafely(inv, options));
            return inv;
        } catch (RuntimeException e) {
            running.remove(caseId);
            throw e;
        }
    }

    @Override
    public List<Investigation> list(String caseId) {
        cases.get(caseId);
        return investigations.findByCase(caseId);
    }

    @Override
    public Investigation get(String caseId, String investigationId) {
        cases.get(caseId);
        return investigations.findById(investigationId).filter(i -> i.caseId().equals(caseId))
                .orElseThrow(() -> DomainException.notFound("No existe la investigación solicitada."));
    }

    @Override
    public List<AgentTask> tasks(String caseId) {
        cases.get(caseId);
        return taskRepository.findByCase(caseId);
    }

    @Override
    public boolean isRunning(String caseId) {
        return running.contains(caseId);
    }

    @Override
    public void awaitIdle(String caseId, long timeoutMillis) throws InterruptedException {
        long deadline = clock.millis() + timeoutMillis;
        while (running.contains(caseId) && clock.millis() < deadline) {
            Thread.sleep(50);
        }
    }

    // ------------------------------------------------------------------ ejecucion

    private void runSafely(Investigation inv, RunOptions options) {
        try {
            run(inv, options);
        } catch (Throwable t) {
            LOG.error("La investigacion " + inv.id() + " fallo de forma inesperada", t);
            String msg = "Error interno del coordinador: " + LogSanitizer.safe(t.getMessage());
            Investigation failed = investigations.save(inv.finish(InvestigationStatus.FAILED, null, RiskLevel.UNKNOWN, null,
                    List.of(), List.of(), List.of(msg), clock.instant()));
            cases.changeStatus(inv.caseId(), CaseStatus.FAILED, msg);
            events.publish(inv.caseId(), inv.id(), EventType.ERROR, inv.id(), "coordinator", msg, null);
            events.publish(inv.caseId(), inv.id(), EventType.INVESTIGATION_COMPLETED, inv.id(), "coordinator",
                    "La investigación terminó con error.", Map.of("status", failed.status().name()));
        } finally {
            running.remove(inv.caseId());
        }
    }

    private void run(Investigation inv, RunOptions options) {
        String caseId = inv.caseId();
        List<String> errors = new CopyOnWriteArrayList<>();

        // Fase 1: extraccion visual de las evidencias nuevas (en paralelo).
        List<Evidence> toExtract = evidence.list(caseId).stream().filter(e -> e.extractionStatus() != ExtractionStatus.EXTRACTED).toList();
        List<CompletableFuture<Void>> extractions = toExtract.stream()
                .map(e -> CompletableFuture.runAsync(() -> extract(inv, e, errors), executor)).toList();
        extractions.forEach(CompletableFuture::join);

        List<ClaimToInvestigate> claims = claimsOf(evidence.list(caseId));
        if (claims.isEmpty()) {
            boolean failed = !errors.isEmpty();
            finish(inv, failed ? InvestigationStatus.FAILED : InvestigationStatus.COMPLETED, null, RiskLevel.UNKNOWN,
                    failed ? null : "No se encontraron afirmaciones verificables en las evidencias.", List.of(), List.of(), errors, 0);
            return;
        }

        // Fase 2: investigacion -> auditoria -> (reinvestigacion) con limite de rondas.
        Set<String> alreadyInvestigated = new HashSet<>();
        findings.findCurrentByCase(caseId).forEach(f -> alreadyInvestigated.add(f.claimId()));
        List<ClaimToInvestigate> pending = claims.stream().filter(c -> !alreadyInvestigated.contains(c.claimId())).toList();
        Set<String> requestedSources = new LinkedHashSet<>();
        if (options.sources() == RunOptions.Sources.TODAS) {
            requestedSources.add(AgentIds.SRC_ADVISORY);   // perfil "todas": todas las fuentes autorizadas desde la ronda 1
        }
        String lastSummary = null;
        String reason = pending.isEmpty() ? "Reauditoría del caso" : "Investigación inicial de las afirmaciones nuevas";
        AuditResponse lastAudit = null;
        int round = 1;
        int maxRounds = Math.max(1, config.orchestration().maxRounds());

        while (true) {
            if (!pending.isEmpty()) {
                try {
                    lastSummary = investigateRound(inv, round, pending, claims, reason, new ArrayList<>(requestedSources));
                } catch (RuntimeException e) {
                    errors.add("Agente investigador: " + LogSanitizer.safe(e.getMessage()));
                    break;
                }
            }
            if (findings.findCurrentByCase(caseId).isEmpty()) {
                break;
            }
            if (!options.audit()) {
                break;      // ejecucion sin auditor: el resultado se declara sin auditoria independiente
            }
            AuditResponse audit;
            try {
                audit = auditRound(inv, round, maxRounds, claims);
            } catch (RuntimeException e) {
                errors.add("Agente auditor: " + LogSanitizer.safe(e.getMessage()));
                break;
            }
            lastAudit = audit;
            investigations.save(inv.withRounds(round));
            List<VerificationRequestItem> requests = audit.verificationRequests() == null ? List.of() : audit.verificationRequests();
            if (audit.verdict() == AuditVerdict.NEEDS_MORE_EVIDENCE && !requests.isEmpty() && round < maxRounds) {
                events.publish(caseId, inv.id(), EventType.REINVESTIGATION_REQUESTED, inv.id() + "#r" + round, AgentIds.AUDITOR,
                        "El auditor rechaza la conclusión actual y solicita " + requests.size() + " verificación(es) adicional(es).",
                        Map.of("round", round, "requests", requests));
                pending = requests.stream().map(VerificationRequestItem::claim).toList();
                requestedSources.clear();
                requests.forEach(r -> requestedSources.addAll(r.requestedSources() == null ? List.of() : r.requestedSources()));
                reason = String.join(" | ", requests.stream().map(VerificationRequestItem::reason).distinct().toList());
                round++;
                continue;
            }
            break;
        }

        List<Finding> current = findings.findCurrentByCase(caseId);
        RiskLevel risk = lastAudit != null ? lastAudit.overallRisk()
                : current.stream().map(Finding::risk).reduce(RiskLevel.UNKNOWN, RiskLevel::max);
        List<String> limitations = new ArrayList<>(lastAudit == null || lastAudit.limitations() == null ? List.of() : lastAudit.limitations());
        String assessment;
        if (!options.audit() && lastAudit == null) {
            assessment = lastSummary == null || lastSummary.isBlank() ? "Investigación sin auditoría independiente." : lastSummary;
            limitations.add("Sin auditoría independiente: las conclusiones no fueron revisadas por otro agente (ejecución sin auditor).");
        } else if (lastAudit != null) {
            assessment = lastAudit.assessment();
        } else if (current.isEmpty()) {
            assessment = "No hay hallazgos: la investigación no pudo completarse.";
        } else {
            assessment = "Resultado parcial: los hallazgos no fueron auditados porque el agente auditor no estuvo disponible.";
            limitations.add("Sin auditoría independiente de las conclusiones.");
        }
        InvestigationStatus status = errors.isEmpty() ? InvestigationStatus.COMPLETED
                : (current.isEmpty() ? InvestigationStatus.FAILED : InvestigationStatus.PARTIAL);
        finish(inv, status, lastAudit == null ? null : lastAudit.verdict(), risk, assessment, limitations,
                lastAudit == null || lastAudit.contradictions() == null ? List.of() : lastAudit.contradictions(), errors, round);
    }

    private void finish(Investigation inv, InvestigationStatus status, AuditVerdict verdict, RiskLevel risk, String assessment,
            List<String> limitations, List<Contradiction> contradictions, List<String> errors, int rounds) {
        Investigation done = investigations.save(inv.withRounds(rounds).finish(status, verdict, risk, assessment, limitations,
                contradictions, List.copyOf(errors), clock.instant()));
        CaseStatus caseStatus = switch (status) {
            case COMPLETED -> CaseStatus.COMPLETED;
            case PARTIAL -> CaseStatus.PARTIAL;
            default -> CaseStatus.FAILED;
        };
        String detail = errors.isEmpty() ? assessment : errors.get(0);
        cases.changeStatus(inv.caseId(), caseStatus, detail);
        events.publish(inv.caseId(), inv.id(), EventType.INVESTIGATION_COMPLETED, inv.id(), "coordinator",
                "Investigación finalizada con estado " + status + ".",
                Map.of("status", status.name(), "risk", risk.name(), "verdict", verdict == null ? "NONE" : verdict.name(), "rounds", rounds));
        LOG.info("Investigacion {} finalizada: {}", inv.id(), status);
        if (done.status() == InvestigationStatus.FAILED && errors.isEmpty()) {
            LOG.warn("Investigacion fallida sin errores registrados");
        }
    }

    // ------------------------------------------------------------------ fases

    private void extract(Investigation inv, Evidence e, List<String> errors) {
        String corr = inv.id() + "#extract-" + Ids.shortOf(e.id());
        TaskTracker task = newTask(inv, AgentIds.VISUAL, TaskKind.EXTRACTION, 0, corr);
        try {
            EvidenceServiceInput in = new EvidenceServiceInput(evidence.prepareAnalysis(e));
            VisualRequest request = new VisualRequest(inv.caseId(), e.id(), e.originalName(), in.mime(), in.text());
            delegating(inv, task, "extraer texto, enlaces y afirmaciones de \"" + e.originalName() + "\"", Map.of("evidenceId", e.id()));
            VisualResponse result = withRetry(inv, task, AgentIds.VISUAL,
                    () -> gateway.extract(new AgentCall(corr, task::observe), request, in.image()));
            evidence.saveExtraction(e.id(), ExtractionStatus.EXTRACTED, Json.write(result));
            task.complete("Extraidas " + result.claims().size() + " afirmaciones y " + result.urls().size() + " enlace(s)");
            events.publish(inv.caseId(), inv.id(), EventType.PARTIAL_RESULT, corr, AgentIds.VISUAL,
                    "Evidencia \"" + e.originalName() + "\" analizada: " + result.claims().size() + " afirmaciones, "
                            + result.urls().size() + " enlace(s).",
                    Map.of("evidenceId", e.id(), "claims", result.claims().size(), "urls", result.urls(), "model", String.valueOf(result.model())));
        } catch (RuntimeException ex) {
            evidence.saveExtraction(e.id(), ExtractionStatus.FAILED, null);
            task.fail(ex.getMessage());
            errors.add("Agente visual (" + e.originalName() + "): " + LogSanitizer.safe(ex.getMessage()));
            events.publish(inv.caseId(), inv.id(), EventType.ERROR, corr, AgentIds.VISUAL,
                    "No se pudo analizar \"" + e.originalName() + "\": " + LogSanitizer.safe(ex.getMessage()), Map.of("evidenceId", e.id()));
        }
    }

    private String investigateRound(Investigation inv, int round, List<ClaimToInvestigate> toInvestigate, List<ClaimToInvestigate> all,
            String reason, List<String> sources) {
        String corr = inv.id() + "#r" + round + "-investigate";
        TaskTracker task = newTask(inv, AgentIds.INVESTIGATOR, TaskKind.INVESTIGATION, round, corr);
        Set<String> ids = new HashSet<>();
        toInvestigate.forEach(c -> ids.add(c.claimId()));
        List<ClaimToInvestigate> context = all.stream().filter(c -> !ids.contains(c.claimId())).toList();
        InvestigationRequest request = new InvestigationRequest(inv.caseId(), round, reason, toInvestigate, context, sources);
        delegating(inv, task, "verificar " + toInvestigate.size() + " afirmación(es) (ronda " + round + ")",
                Map.of("round", round, "claims", ids, "requestedSources", sources));
        try {
            InvestigationResponse result = withRetry(inv, task, AgentIds.INVESTIGATOR,
                    () -> gateway.investigate(new AgentCall(corr, task::observe), request));
            for (FindingDto dto : result.findings()) {
                Finding f = findings.saveSupersedingPrevious(toFinding(inv, round, dto));
                events.publish(inv.caseId(), inv.id(), EventType.FINDING, corr, AgentIds.INVESTIGATOR,
                        f.claim() + " -> " + f.status() + " (riesgo " + f.risk() + ")",
                        Map.of("findingId", f.id(), "claimId", f.claimId(), "status", f.status().name(), "risk", f.risk().name(),
                                "subject", String.valueOf(f.subject()), "round", round));
            }
            task.complete(result.summary());
            events.publish(inv.caseId(), inv.id(), EventType.PARTIAL_RESULT, corr, AgentIds.INVESTIGATOR,
                    "Investigación ronda " + round + ": " + result.summary(), Map.of("round", round, "sources", result.sourceCategoriesUsed()));
            return result.summary();
        } catch (RuntimeException ex) {
            task.fail(ex.getMessage());
            events.publish(inv.caseId(), inv.id(), EventType.ERROR, corr, AgentIds.INVESTIGATOR,
                    "El agente investigador no pudo completar la tarea: " + LogSanitizer.safe(ex.getMessage()), Map.of("round", round));
            throw ex;
        }
    }

    private AuditResponse auditRound(Investigation inv, int round, int maxRounds, List<ClaimToInvestigate> claims) {
        String corr = inv.id() + "#r" + round + "-audit";
        TaskTracker task = newTask(inv, AgentIds.AUDITOR, TaskKind.AUDIT, round, corr);
        List<FindingDto> dtos = findings.findCurrentByCase(inv.caseId()).stream().map(InvestigationCoordinatorImpl::toDto).toList();
        AuditRequest request = new AuditRequest(inv.caseId(), round, maxRounds, dtos, claims);
        delegating(inv, task, "auditar " + dtos.size() + " hallazgo(s) (ronda " + round + ")", Map.of("round", round, "findings", dtos.size()));
        try {
            AuditResponse audit = withRetry(inv, task, AgentIds.AUDITOR, () -> gateway.audit(new AgentCall(corr, task::observe), request));
            task.complete("Veredicto " + audit.verdict() + ", riesgo " + audit.overallRisk()
                    + (audit.auditor() == null || audit.auditor().isBlank() ? "" : " · " + audit.auditor()));
            for (Contradiction c : audit.contradictions() == null ? List.<Contradiction>of() : audit.contradictions()) {
                events.publish(inv.caseId(), inv.id(), EventType.CONTRADICTION, corr, AgentIds.AUDITOR,
                        "Contradicción detectada: " + c.description(), Map.of("id", c.id(), "subject", String.valueOf(c.subject()),
                                "claimIds", c.claimIds(), "round", round));
            }
            events.publish(inv.caseId(), inv.id(), EventType.AUDIT_COMPLETED, corr, AgentIds.AUDITOR,
                    "Auditoría ronda " + round + ": " + audit.verdict() + ". " + audit.assessment(),
                    auditPayload(round, audit));
            return audit;
        } catch (RuntimeException ex) {
            task.fail(ex.getMessage());
            events.publish(inv.caseId(), inv.id(), EventType.ERROR, corr, AgentIds.AUDITOR,
                    "El agente auditor no pudo completar la tarea: " + LogSanitizer.safe(ex.getMessage()), Map.of("round", round));
            throw ex;
        }
    }

    // ------------------------------------------------------------------ utilidades

    /** Datos de la auditoria para el evento; la identidad del auditor (version de agente y de politica) solo si la informo. */
    private static Map<String, Object> auditPayload(int round, AuditResponse audit) {
        Map<String, Object> m = new java.util.LinkedHashMap<>();
        m.put("round", round);
        m.put("verdict", audit.verdict().name());
        m.put("risk", audit.overallRisk().name());
        if (audit.auditor() != null && !audit.auditor().isBlank()) {
            m.put("auditor", audit.auditor());
        }
        return m;
    }

    /** Delegacion A2A real (agente remoto) o llamada interna a una capacidad de Core: son eventos distintos y nunca se confunden. */
    private void delegating(Investigation inv, TaskTracker task, String what, Object payload) {
        String transport = gateway.transportOf(task.agent());
        boolean remote = "A2A".equals(transport);
        Map<String, Object> body = new java.util.LinkedHashMap<>();
        if (payload instanceof Map<?, ?> m) {
            m.forEach((k, v) -> body.put(String.valueOf(k), v));
        }
        body.put("transport", transport);
        events.publish(inv.caseId(), inv.id(), remote ? EventType.A2A_DELEGATION : EventType.LOCAL_CALL, task.correlationId(), task.agent(),
                (remote ? "Delegacion A2A a " : "Llamada interna a ") + task.agent() + ": " + what, body);
    }

    private <T> T withRetry(Investigation inv, TaskTracker task, String agent, Supplier<T> call) {
        int attempts = Math.max(0, config.orchestration().retries()) + 1;
        AgentUnavailableException last = null;
        for (int i = 1; i <= attempts; i++) {
            try {
                return call.get();
            } catch (AgentUnavailableException e) {
                last = e;
                events.publish(inv.caseId(), inv.id(), EventType.ERROR, task.correlationId(), agent,
                        "El agente " + agent + " no esta disponible (intento " + i + " de " + attempts + ").", Map.of("attempt", i));
                if (i < attempts) {
                    try {
                        Thread.sleep(config.orchestration().backoffMillis() * i);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        throw new AgentTaskFailedException("Interrumpido durante el reintento");
                    }
                }
            }
        }
        throw new AgentTaskFailedException("El agente " + agent + " no esta disponible tras " + attempts + " intento(s): "
                + (last == null ? "" : LogSanitizer.safe(last.getMessage())));
    }

    private TaskTracker newTask(Investigation inv, String agent, TaskKind kind, int round, String correlationId) {
        AgentTask task = taskRepository.save(new AgentTask(Ids.newId(), inv.id(), inv.caseId(), agent, kind, round, "SUBMITTED", null, null,
                correlationId, null, null, clock.instant(), clock.instant()));
        String transport = gateway.transportOf(agent);
        events.publish(inv.caseId(), inv.id(), EventType.TASK_CREATED, correlationId, agent, "Tarea creada para " + agent + " (" + kind + ").",
                Map.of("taskId", task.id(), "kind", kind.name(), "round", round, "transport", transport));
        return new TaskTracker(inv, task, transport);
    }

    private Finding toFinding(Investigation inv, int round, FindingDto d) {
        return new Finding(Ids.newId(), inv.id(), inv.caseId(), round, d.claimId(), d.evidenceId(), d.claimType(), d.subject(), d.claim(),
                d.status(), d.risk(), d.sources() == null ? List.of() : d.sources(), d.agent(), d.analyzedAt(), d.explanation(),
                d.limitations() == null ? List.of() : d.limitations(), d.verifications() == null ? List.of() : d.verifications(), false);
    }

    static FindingDto toDto(Finding f) {
        return new FindingDto(f.claimId(), f.evidenceId(), f.claimType(), f.subject(), f.claim(), f.status(), f.risk(), f.sources(),
                f.agent(), f.analyzedAt(), f.explanation(), f.limitations(), f.verifications());
    }

    private List<ClaimToInvestigate> claimsOf(List<Evidence> evidences) {
        Map<String, ClaimToInvestigate> out = new LinkedHashMap<>();
        for (Evidence e : evidences) {
            if (e.extractionStatus() != ExtractionStatus.EXTRACTED || e.extractionJson() == null) {
                continue;
            }
            VisualResponse x = Json.read(e.extractionJson(), VisualResponse.class);
            for (ExtractedClaim c : x.claims() == null ? List.<ExtractedClaim>of() : x.claims()) {
                String id = Ids.shortOf(e.id()) + "-" + c.id();
                out.put(id, new ClaimToInvestigate(id, e.id(), c.type(), c.value(), c.text()));
            }
        }
        return new ArrayList<>(out.values());
    }

    private record EvidenceServiceInput(EvidenceService.AnalysisInput input) {
        String mime() {
            return input.mimeType();
        }

        String text() {
            return input.text();
        }

        byte[] image() {
            return input.image();
        }
    }

    /** Mantiene el estado de la tarea A2A y publica cada cambio de estado observado. */
    private final class TaskTracker {
        private final Investigation inv;
        private volatile AgentTask task;
        private volatile String lastState = "";
        private final String transport;

        TaskTracker(Investigation inv, AgentTask task, String transport) {
            this.inv = inv;
            this.task = task;
            this.transport = transport;
        }

        String correlationId() {
            return task.correlationId();
        }

        String agent() {
            return task.agent();
        }

        void observe(AgentGateway.TaskObservation o) {
            synchronized (this) {
                task = taskRepository.save(task.withState(o.state(), o.a2aTaskId(), o.contextId(), clock.instant()));
                if (o.detail() != null) {
                    publishToolCall(o.detail());
                }
                if (!o.state().equals(lastState)) {
                    lastState = o.state();
                    events.publish(inv.caseId(), inv.id(), EventType.TASK_UPDATE, task.correlationId(), task.agent(),
                            ("A2A".equals(transport) ? "Tarea A2A de " : "Tarea interna de ") + task.agent() + ": " + o.state(),
                            Map.of("state", o.state(), "a2aTaskId", String.valueOf(o.a2aTaskId()), "contextId", String.valueOf(o.contextId()),
                                    "transport", transport));
                }
            }
        }

        /** Paso ReAct real recibido por A2A: se publica y persiste como evento TOOL_CALL (accion + observacion, sin razonamiento privado). */
        private void publishToolCall(String json) {
            try {
                ReactStep step = Json.read(json, ReactStep.class);
                events.publish(inv.caseId(), inv.id(), EventType.TOOL_CALL, task.correlationId(), task.agent(),
                        step.tool() + (step.target() == null || step.target().isBlank() ? "" : "(" + step.target() + ")") + " -> " + step.observation(), step);
            } catch (RuntimeException e) {
                LOG.warn("Paso ReAct ilegible recibido de {}: {}", task.agent(), LogSanitizer.safe(e.getMessage()));
            }
        }

        void complete(String summary) {
            synchronized (this) {
                task = taskRepository.save(task.finished("COMPLETED", summary, null, clock.instant()));
            }
        }

        void fail(String error) {
            synchronized (this) {
                task = taskRepository.save(task.finished("FAILED", null, LogSanitizer.safe(error), clock.instant()));
            }
        }
    }
}
