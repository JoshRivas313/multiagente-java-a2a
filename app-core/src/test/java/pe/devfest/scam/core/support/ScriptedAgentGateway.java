package pe.devfest.scam.core.support;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import jakarta.annotation.Priority;
import jakarta.inject.Singleton;
import jakarta.enterprise.inject.Alternative;
import pe.devfest.scam.contracts.AgentIds;
import pe.devfest.scam.contracts.AuditRequest;
import pe.devfest.scam.contracts.AuditResponse;
import pe.devfest.scam.contracts.AuditVerdict;
import pe.devfest.scam.contracts.ClaimToInvestigate;
import pe.devfest.scam.contracts.ClaimType;
import pe.devfest.scam.contracts.ExtractedClaim;
import pe.devfest.scam.contracts.FindingDto;
import pe.devfest.scam.contracts.InvestigationRequest;
import pe.devfest.scam.contracts.InvestigationResponse;
import pe.devfest.scam.contracts.RiskLevel;
import pe.devfest.scam.contracts.VerificationRecord;
import pe.devfest.scam.contracts.VerificationRequestItem;
import pe.devfest.scam.contracts.VerificationStatus;
import pe.devfest.scam.contracts.VisualResponse;
import pe.devfest.scam.contracts.VisualRequest;
import pe.devfest.scam.core.investigation.service.AgentGateway;

/**
 * DOBLE DE PRUEBA del puerto AgentGateway: permite ejercitar el coordinador (rondas, reintentos, fallos) sin Gemma.
 * La comunicacion A2A real se prueba en los modulos de cada agente y en el script e2e; esto NO es una integracion real.
 */
@Alternative
@Priority(1)
@Singleton // sin proxy: los tests leen y escriben sus campos publicos directamente
public class ScriptedAgentGateway implements AgentGateway {

    private static final Pattern URL = Pattern.compile("https?://[^\\s]+");

    public volatile boolean visualDown;
    public volatile boolean investigatorDown;
    public volatile boolean auditorDown;
    public volatile long investigatorDelayMillis;
    /** Agentes que este doble reporta como llamadas internas (transporte LOCAL) en vez de A2A. */
    public volatile java.util.Set<String> local = java.util.Set.of();
    public volatile Function<AuditRequest, AuditResponse> auditScript = ScriptedAgentGateway::defaultAudit;

    public final AtomicInteger visualCalls = new AtomicInteger();
    public final AtomicInteger investigatorCalls = new AtomicInteger();
    public final AtomicInteger auditorCalls = new AtomicInteger();
    public final List<InvestigationRequest> investigationRequests = new CopyOnWriteArrayList<>();
    public final List<AuditRequest> auditRequests = new CopyOnWriteArrayList<>();

    public void reset() {
        visualDown = false;
        investigatorDown = false;
        auditorDown = false;
        investigatorDelayMillis = 0;
        auditScript = ScriptedAgentGateway::defaultAudit;
        local = java.util.Set.of();
        visualCalls.set(0);
        investigatorCalls.set(0);
        auditorCalls.set(0);
        investigationRequests.clear();
        auditRequests.clear();
    }

    @Override
    public String transportOf(String agentId) {
        return local.contains(agentId) ? "LOCAL" : "A2A";
    }

    @Override
    public List<AgentStatus> discover() {
        return List.of(
                new AgentStatus(AgentIds.VISUAL, "Agente visual", "http://test:1", !visualDown, "d", List.of("extract-evidence"), "0.3.0", visualDown ? "caido" : null),
                new AgentStatus(AgentIds.INVESTIGATOR, "Agente investigador", "http://test:2", !investigatorDown, "d", List.of("investigate-claims"), "0.3.0", null),
                new AgentStatus(AgentIds.AUDITOR, "Agente auditor", "http://test:3", !auditorDown, "d", List.of("audit-findings"), "0.3.0", null));
    }

    @Override
    public VisualResponse extract(AgentCall call, VisualRequest request, byte[] image) {
        visualCalls.incrementAndGet();
        if (visualDown) {
            throw new AgentUnavailableException("visual caido", null);
        }
        String text = request.textContent() == null ? "" : request.textContent();
        if (text.contains("FALLA")) {
            call.observer().accept(new TaskObservation(AgentIds.VISUAL, "t-v", "c-v", "FAILED", null));
            throw new AgentTaskFailedException("El modelo no devolvio un resultado utilizable");
        }
        observe(call, AgentIds.VISUAL);
        List<String> urls = new ArrayList<>();
        List<ExtractedClaim> claims = new ArrayList<>();
        Matcher m = URL.matcher(text);
        int i = 1;
        while (m.find()) {
            urls.add(m.group());
            claims.add(new ExtractedClaim("c" + i++, ClaimType.URL, m.group(), "Enlace " + m.group(), m.group()));
            if (text.toLowerCase().contains("oficial")) {
                claims.add(new ExtractedClaim("c" + i++, ClaimType.OFFICIAL_ASSERTION, m.group(), "Afirma que " + m.group() + " es oficial", text));
            }
        }
        return new VisualResponse(request.evidenceId(), text, urls, List.of(), List.of(), claims, "scripted", "test");
    }

    @Override
    public InvestigationResponse investigate(AgentCall call, InvestigationRequest request) {
        investigatorCalls.incrementAndGet();
        investigationRequests.add(request);
        if (investigatorDown) {
            throw new AgentUnavailableException("investigador caido", null);
        }
        sleep(investigatorDelayMillis);
        observe(call, AgentIds.INVESTIGATOR);
        emitStep(call, AgentIds.INVESTIGATOR, 1, "inspect_domain", "1", "dominio analizado");
        emitStep(call, AgentIds.INVESTIGATOR, 2, "check_registry", "1", "No figura como dominio oficial");
        boolean advisory = request.round() > 1 || (request.requestedSources() != null && request.requestedSources().contains(AgentIds.SRC_ADVISORY));
        List<FindingDto> findings = new ArrayList<>();
        for (ClaimToInvestigate c : request.claims()) {
            List<VerificationRecord> records = new ArrayList<>();
            records.add(new VerificationRecord("DomainInspectionTool", c.value(), "indicadores", true, null, Instant.now()));
            VerificationStatus status = VerificationStatus.SUSPICIOUS;
            if (advisory) {
                records.add(new VerificationRecord("AdvisoryFeedTool.lookup", c.value(), "Alerta encontrada", true, null, Instant.now()));
                status = VerificationStatus.REFUTED;
            }
            findings.add(new FindingDto(c.claimId(), c.evidenceId(), c.type(), c.value(), c.text(), status, RiskLevel.HIGH, List.of(),
                    AgentIds.INVESTIGATOR, Instant.now(), "explicacion " + status, List.of("limite"), records));
        }
        return new InvestigationResponse(request.caseId(), request.round(), findings, List.of(AgentIds.SRC_REGISTRY), "resumen ronda " + request.round());
    }

    @Override
    public AuditResponse audit(AgentCall call, AuditRequest request) {
        auditorCalls.incrementAndGet();
        auditRequests.add(request);
        if (auditorDown) {
            throw new AgentUnavailableException("auditor caido", null);
        }
        observe(call, AgentIds.AUDITOR);
        emitStep(call, AgentIds.AUDITOR, 1, "check_source_coverage", "", "hallazgos revisados");
        return auditScript.apply(request);
    }

    /** Auditoria por defecto: rechaza mientras algun hallazgo SUSPICIOUS no tenga segunda fuente (respeta el limite de rondas). */
    public static AuditResponse defaultAudit(AuditRequest req) {
        List<VerificationRequestItem> requests = new ArrayList<>();
        for (FindingDto f : req.findings()) {
            boolean advisoryDone = f.verifications().stream().anyMatch(v -> v.tool().startsWith("AdvisoryFeedTool"));
            if (f.status() == VerificationStatus.SUSPICIOUS && !advisoryDone) {
                ClaimToInvestigate claim = req.claims().stream().filter(c -> c.claimId().equals(f.claimId())).findFirst().orElseThrow();
                requests.add(new VerificationRequestItem(claim, "Falta una segunda fuente independiente", List.of(AgentIds.SRC_ADVISORY)));
            }
        }
        AuditVerdict verdict = requests.isEmpty() ? AuditVerdict.ACCEPTED
                : (req.round() >= req.maxRounds() ? AuditVerdict.INCONCLUSIVE : AuditVerdict.NEEDS_MORE_EVIDENCE);
        return new AuditResponse(req.caseId(), req.round(), verdict, RiskLevel.HIGH, List.of(), requests, "valoracion " + verdict, List.of("limite global"));
    }

    private static void emitStep(AgentCall call, String agent, int n, String tool, String target, String observation) {
        var step = new pe.devfest.scam.contracts.ReactStep(n, agent, "objetivo " + tool, tool, target, observation, true, 12, "MODEL", Instant.now());
        call.observer().accept(new TaskObservation(agent, "task-" + agent, "ctx-" + agent, "WORKING", pe.devfest.scam.contracts.Json.write(step)));
    }

    private static void observe(AgentCall call, String agent) {
        call.observer().accept(new TaskObservation(agent, "task-" + agent, "ctx-" + agent, "SUBMITTED", null));
        call.observer().accept(new TaskObservation(agent, "task-" + agent, "ctx-" + agent, "WORKING", null));
        call.observer().accept(new TaskObservation(agent, "task-" + agent, "ctx-" + agent, "COMPLETED", null));
    }

    private static void sleep(long ms) {
        if (ms > 0) {
            try {
                Thread.sleep(ms);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }
}
