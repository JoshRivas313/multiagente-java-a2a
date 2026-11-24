package pe.devfest.scam.auditor.model;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class NarrativeGuardTest {

    private static final String FACTS = "- Legitimidad del enlace https://bancoandino-validar.com/x => SUSPICIOUS";

    @Test
    void acceptsNarrativesThatOnlyUseKnownDomains() {
        assertThat(NarrativeGuard.acceptable("El dominio bancoandino-validar.com sigue en duda.", FACTS)).isTrue();
    }

    @Test
    void rejectsUnknownDomainsEmptyAndHugeNarratives() {
        assertThat(NarrativeGuard.acceptable("Consulta https://otra-fuente.example", FACTS)).isFalse();
        assertThat(NarrativeGuard.acceptable("", FACTS)).isFalse();
        assertThat(NarrativeGuard.acceptable("a".repeat(1201), FACTS)).isFalse();
    }
}
