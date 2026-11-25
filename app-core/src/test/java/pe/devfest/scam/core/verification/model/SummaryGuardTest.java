package pe.devfest.scam.core.verification.model;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class SummaryGuardTest {

    private static final String FACTS = "- Legitimidad del enlace https://bancoandino-validar.com/acceso => REFUTED (CSIRT-DEMO)";

    @Test
    void acceptsTextThatOnlyMentionsDomainsFromTheFacts() {
        assertThat(SummaryGuard.acceptable("El dominio bancoandino-validar.com fue reportado.", FACTS)).isTrue();
        assertThat(SummaryGuard.acceptable("No hay enlaces en este resumen.", FACTS)).isTrue();
    }

    @Test
    void rejectsInventedDomainsOrLinks() {
        assertThat(SummaryGuard.acceptable("Visita https://seguro-oficial.example para verificar.", FACTS)).isFalse();
        assertThat(SummaryGuard.acceptable("Segun ejemplo.org es seguro.", FACTS)).isFalse();
    }

    @Test
    void rejectsEmptyOrExcessivelyLongText() {
        assertThat(SummaryGuard.acceptable("  ", FACTS)).isFalse();
        assertThat(SummaryGuard.acceptable(null, FACTS)).isFalse();
        assertThat(SummaryGuard.acceptable("a".repeat(901), FACTS)).isFalse();
    }
}
