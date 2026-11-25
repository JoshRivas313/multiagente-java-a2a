package pe.devfest.scam.core.investigation.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

import pe.devfest.scam.contracts.AgentIds;
import pe.devfest.scam.contracts.AuditRequest;
import pe.devfest.scam.contracts.AuditResponse;
import pe.devfest.scam.contracts.AuditVerdict;
import pe.devfest.scam.contracts.InvestigationRequest;
import pe.devfest.scam.contracts.InvestigationResponse;
import pe.devfest.scam.contracts.ReactStep;
import pe.devfest.scam.contracts.RiskLevel;
import pe.devfest.scam.contracts.VisualRequest;
import pe.devfest.scam.contracts.VisualResponse;
import pe.devfest.scam.core.config.InvestigationConfig;
import pe.devfest.scam.core.extraction.service.EvidenceExtractionUseCase;
import pe.devfest.scam.core.investigation.service.AgentGateway.AgentCall;
import pe.devfest.scam.core.investigation.service.AgentGateway.AgentStatus;
import pe.devfest.scam.core.investigation.service.AgentGateway.AgentTaskFailedException;
import pe.devfest.scam.core.investigation.service.AgentGateway.TaskObservation;
import pe.devfest.scam.core.investigation.service.RemoteAgentGateway;
import pe.devfest.scam.core.verification.service.ClaimInvestigationUseCase;

/** El gateway hibrido invoca en proceso Lumen y Nexo y solo delega la auditoria por A2A (o todo por A2A si se configura asi). */
class HybridAgentGatewayTest {

    /** Doble del puerto remoto: cuenta las llamadas y devuelve respuestas fijas. */
    static final class FakeRemote implements RemoteAgentGateway {
        final AtomicInteger extract = new AtomicInteger();
        final AtomicInteger investigate = new AtomicInteger();
        final AtomicInteger audit = new AtomicInteger();

        @Override
        public AgentStatus status(String agentId) {
            return new AgentStatus(agentId, "remoto " + agentId, "http://x:1", true, "d", List.of(), "0.3.0", null);
        }

        @Override
        public List<AgentStatus> discover() {
            return List.of();
        }

        @Override
        public VisualResponse extract(AgentCall call, VisualRequest request, byte[] image) {
            extract.incrementAndGet();
            return null;
        }

        @Override
        public InvestigationResponse investigate(AgentCall call, InvestigationRequest request) {
            investigate.incrementAndGet();
            return null;
        }

        @Override
        public AuditResponse audit(AgentCall call, AuditRequest request) {
            audit.incrementAndGet();
            return new AuditResponse("c", 1, AuditVerdict.ACCEPTED, RiskLevel.LOW, List.of(), List.of(), "ok", List.of());
        }
    }

    private static InvestigationConfig config(boolean local) {
        return new InvestigationConfig() {
            @Override public boolean audit() { return true; }
            @Override public String sources() { return "todas"; }
            @Override public boolean localAgents() { return local; }
        };
    }

    private static final VisualRequest VREQ = new VisualRequest("c", "e", "f.png", "image/png", null);
    private static final InvestigationRequest IREQ = new InvestigationRequest("c", 1, "r", List.of(), List.of(), List.of());

    private final List<TaskObservation> seen = new ArrayList<>();
    private final AgentCall call = new AgentCall("corr", seen::add);

    private static VisualResponse visualResponse() {
        return new VisualResponse("e", "t", List.of(), List.of(), List.of(), List.of(), "m", "test");
    }

    @Test
    void extractionRunsInProcessAndReportsTheLifecycleWithoutA2aIds() {
        FakeRemote remote = new FakeRemote();
        EvidenceExtractionUseCase local = (req, img) -> visualResponse();
        var gateway = new HybridAgentGateway(local, (ClaimInvestigationUseCase) (r, l) -> null, remote, config(true));

        VisualResponse out = gateway.extract(call, VREQ, null);

        assertThat(out.evidenceId()).isEqualTo("e");
        assertThat(remote.extract.get()).as("no se usa la red").isZero();
        assertThat(seen).extracting(TaskObservation::state).containsExactly("SUBMITTED", "WORKING", "COMPLETED");
        assertThat(seen).allMatch(o -> o.a2aTaskId() == null && o.contextId() == null);      // una llamada interna no tiene ids A2A
    }

    @Test
    void investigationForwardsEachReactStepAsAWorkingObservation() {
        ClaimInvestigationUseCase local = (req, listener) -> {
            listener.onStep(new ReactStep(1, AgentIds.INVESTIGATOR, "obj", "inspect_domain", "1", "ok", true, 3, "MODEL", Instant.now()));
            listener.onStep(new ReactStep(2, AgentIds.INVESTIGATOR, "obj", "check_registry", "1", "ok", true, 1, "GUARD", Instant.now()));
            return new InvestigationResponse("c", 1, List.of(), List.of(), "resumen");
        };
        var gateway = new HybridAgentGateway(null, local, new FakeRemote(), config(true));

        InvestigationResponse out = gateway.investigate(call, IREQ);

        assertThat(out.summary()).isEqualTo("resumen");
        assertThat(seen).filteredOn(o -> o.detail() != null).hasSize(2)
                .allSatisfy(o -> assertThat(o.state()).isEqualTo("WORKING"))
                .anySatisfy(o -> assertThat(o.detail()).contains("\"origin\":\"GUARD\""));    // el origen real de cada paso se conserva
        assertThat(seen.get(seen.size() - 1).state()).isEqualTo("COMPLETED");
    }

    @Test
    void aFailureInsideACapabilityBecomesAFailedTaskNotAnUnavailableAgent() {
        EvidenceExtractionUseCase local = (req, img) -> {
            throw new IllegalStateException("el modelo no devolvio JSON");
        };
        var gateway = new HybridAgentGateway(local, null, new FakeRemote(), config(true));

        assertThatThrownBy(() -> gateway.extract(call, VREQ, null)).isInstanceOf(AgentTaskFailedException.class).hasMessageContaining("el modelo no devolvio JSON");
        assertThat(seen).extracting(TaskObservation::state).containsExactly("SUBMITTED", "WORKING", "FAILED");
    }

    @Test
    void theAuditAlwaysGoesToTheRemoteAgent() {
        FakeRemote remote = new FakeRemote();
        var gateway = new HybridAgentGateway(null, null, remote, config(true));

        AuditResponse out = gateway.audit(call, new AuditRequest("c", 1, 3, List.of(), List.of()));

        assertThat(out.verdict()).isEqualTo(AuditVerdict.ACCEPTED);
        assertThat(remote.audit.get()).isEqualTo(1);
    }

    @Test
    void transportReflectsWhatActuallyCrossesTheNetwork() {
        var local = new HybridAgentGateway(null, null, new FakeRemote(), config(true));
        assertThat(local.transportOf(AgentIds.VISUAL)).isEqualTo("LOCAL");
        assertThat(local.transportOf(AgentIds.INVESTIGATOR)).isEqualTo("LOCAL");
        assertThat(local.transportOf(AgentIds.AUDITOR)).isEqualTo("A2A");

        var legacy = new HybridAgentGateway(null, null, new FakeRemote(), config(false));
        assertThat(legacy.transportOf(AgentIds.VISUAL)).isEqualTo("A2A");
        assertThat(legacy.transportOf(AgentIds.INVESTIGATOR)).isEqualTo("A2A");
    }

    @Test
    void legacyModeSendsEverythingThroughA2aAsInTheOriginalArchitecture() {
        FakeRemote remote = new FakeRemote();
        var gateway = new HybridAgentGateway((req, img) -> visualResponse(), (r, l) -> null, remote, config(false));

        gateway.extract(call, VREQ, null);
        gateway.investigate(call, IREQ);

        assertThat(remote.extract.get()).isEqualTo(1);
        assertThat(remote.investigate.get()).isEqualTo(1);
        assertThat(seen).as("las observaciones las emite el cliente A2A, no el gateway").isEmpty();
    }

    @Test
    void discoveryDistinguishesInternalCapabilitiesFromRemoteAgents() {
        var gateway = new HybridAgentGateway(null, null, new FakeRemote(), config(true));

        List<AgentStatus> agents = gateway.discover();

        assertThat(agents).extracting(AgentStatus::agentId).containsExactly(AgentIds.VISUAL, AgentIds.INVESTIGATOR, AgentIds.AUDITOR);
        assertThat(agents).extracting(AgentStatus::transport).containsExactly("LOCAL", "LOCAL", "A2A");
        assertThat(agents.get(0).url()).as("una capacidad interna no tiene endpoint").isNull();
        assertThat(agents.get(2).url()).isEqualTo("http://x:1");
    }
}
