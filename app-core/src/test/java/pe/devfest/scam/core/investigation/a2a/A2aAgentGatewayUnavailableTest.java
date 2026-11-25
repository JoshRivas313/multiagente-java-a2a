package pe.devfest.scam.core.investigation.a2a;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;

import pe.devfest.scam.contracts.ClaimToInvestigate;
import pe.devfest.scam.contracts.ClaimType;
import pe.devfest.scam.contracts.AgentIds;
import pe.devfest.scam.contracts.AuditRequest;
import pe.devfest.scam.core.config.ScamConfig;
import pe.devfest.scam.core.investigation.service.AgentGateway;

/** Gateway A2A REAL contra puertos donde no hay ningun agente: debe fallar de forma controlada, sin inventar resultados. */
class A2aAgentGatewayUnavailableTest {

    private static A2aAgentGateway gateway() {
        ScamConfig config = new ScamConfig() {
            public Storage storage() { return null; }
            public Limits limits() { return null; }
            public Orchestration orchestration() { return null; }
            public Agents agents() {
                return new Agents() {
                    public String auditorUrl() { return "http://127.0.0.1:1"; }
                    public int taskTimeoutSeconds() { return 5; }
                    public int cardTimeoutSeconds() { return 2; }
                };
            }
        };
        return new A2aAgentGateway(config);
    }

    @Test
    void theAuditorIsReportedAsUnavailableWithAReason() {
        AgentGateway.AgentStatus status = gateway().status(AgentIds.AUDITOR);
        assertThat(status.available()).isFalse();
        assertThat(status.error()).isNotBlank();
        assertThat(status.transport()).isEqualTo("A2A");
    }

    @Test
    void onlyTheAuditorIsARemoteAgent() {
        assertThatThrownBy(() -> gateway().status(AgentIds.INVESTIGATOR)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void sendingAnAuditToAnUnreachableAgentRaisesAgentUnavailable() {
        var call = new AgentGateway.AgentCall("corr", o -> {
        });
        var request = new AuditRequest("c", 1, 3, List.of(), List.of(new ClaimToInvestigate("a", "e", ClaimType.URL, "http://x.example", "t")));
        assertThatThrownBy(() -> gateway().audit(call, request)).isInstanceOf(AgentGateway.AgentUnavailableException.class)
                .hasMessageContaining("Agent Card");
    }
}
