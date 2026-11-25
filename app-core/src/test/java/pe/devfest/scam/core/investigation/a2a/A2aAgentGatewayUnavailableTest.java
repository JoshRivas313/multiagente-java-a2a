package pe.devfest.scam.core.investigation.a2a;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;

import pe.devfest.scam.contracts.ClaimToInvestigate;
import pe.devfest.scam.contracts.ClaimType;
import pe.devfest.scam.contracts.InvestigationRequest;
import pe.devfest.scam.contracts.VisualRequest;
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
                    public String visualUrl() { return "http://127.0.0.1:1"; }
                    public String investigatorUrl() { return "http://127.0.0.1:1"; }
                    public String auditorUrl() { return "http://127.0.0.1:1"; }
                    public int taskTimeoutSeconds() { return 5; }
                    public int cardTimeoutSeconds() { return 2; }
                };
            }
        };
        return new A2aAgentGateway(config);
    }

    @Test
    void discoveryReportsEveryAgentAsUnavailableWithAReason() {
        List<AgentGateway.AgentStatus> statuses = gateway().discover();
        assertThat(statuses).hasSize(3).allMatch(s -> !s.available()).allMatch(s -> s.error() != null && !s.error().isBlank());
    }

    @Test
    void sendingATaskToAnUnreachableAgentRaisesAgentUnavailable() {
        var call = new AgentGateway.AgentCall("corr", o -> {
        });
        var request = new InvestigationRequest("c", 1, "r", List.of(new ClaimToInvestigate("a", "e", ClaimType.URL, "http://x.example", "t")),
                List.of(), List.of());
        assertThatThrownBy(() -> gateway().investigate(call, request)).isInstanceOf(AgentGateway.AgentUnavailableException.class)
                .hasMessageContaining("Agent Card");
        assertThatThrownBy(() -> gateway().extract(call, new VisualRequest("c", "e", "f.txt", "text/plain", "hola"), null))
                .isInstanceOf(AgentGateway.AgentUnavailableException.class);
    }
}
