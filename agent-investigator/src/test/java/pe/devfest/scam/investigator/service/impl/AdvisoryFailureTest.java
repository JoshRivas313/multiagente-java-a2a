package pe.devfest.scam.investigator.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import pe.devfest.scam.contracts.AgentIds;
import pe.devfest.scam.contracts.ClaimToInvestigate;
import pe.devfest.scam.contracts.ClaimType;
import pe.devfest.scam.contracts.FindingDto;
import pe.devfest.scam.contracts.InvestigationRequest;
import pe.devfest.scam.contracts.VerificationStatus;
import pe.devfest.scam.investigator.service.AdvisoryFeedPort;
import pe.devfest.scam.investigator.service.ClaimInvestigationUseCase;

/** Si el boletin de alertas falla (tiempo agotado, error), no cuenta como segunda fuente consultada: el hallazgo debe decirlo. */
@SpringBootTest(properties = "agent.public-url=http://127.0.0.1:18082")
class AdvisoryFailureTest {

    @Autowired ClaimInvestigationUseCase useCase;
    @MockitoBean AdvisoryFeedPort advisory;

    @Test
    void aFailedAdvisoryLookupIsNotPresentedAsCorroboration() {
        when(advisory.sourceName()).thenReturn("Boletín de prueba");
        when(advisory.findDomain(anyString())).thenThrow(new IllegalStateException("tiempo agotado"));
        var claim = new ClaimToInvestigate("a", "e1", ClaimType.URL, "https://bancoandino-validar.com/acceso", "texto a");

        var response = useCase.investigate(new InvestigationRequest("case", 1, "prueba", List.of(claim), List.of(), List.of(AgentIds.SRC_ADVISORY)));

        FindingDto f = response.findings().stream().filter(x -> x.claimId().equals("a")).findFirst().orElseThrow();
        // El intento fallido queda registrado, pero el boletin no confirma ni refuta nada...
        assertThat(f.verifications()).anyMatch(v -> v.tool().startsWith("AdvisoryFeedTool") && !v.success());
        assertThat(f.status()).isEqualTo(VerificationStatus.SUSPICIOUS);
        // ...y el hallazgo conserva la limitacion: falta una segunda fuente independiente que corrobore.
        assertThat(f.limitations()).anyMatch(l -> l.contains("falta corroboración independiente"));
    }
}
