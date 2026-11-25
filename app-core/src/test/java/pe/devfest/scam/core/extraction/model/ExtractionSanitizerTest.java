package pe.devfest.scam.core.extraction.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import pe.devfest.scam.contracts.ClaimType;
import pe.devfest.scam.contracts.ExtractedClaim;
import pe.devfest.scam.contracts.VisualResponse;

class ExtractionSanitizerTest {

    private static final String SMS = "BANCO ANDINO: Su cuenta sera SUSPENDIDA en 24 horas por seguridad. "
            + "Valide sus datos y su clave ingresando a https://bancoandino-validar.com/acceso";

    private static ModelDraft draft(String text, List<String> urls, List<String> senders, List<String> orgs) {
        return new ModelDraft(text, urls, senders, orgs, List.of());
    }

    private static List<ClaimType> types(VisualResponse x) {
        return x.claims().stream().map(ExtractedClaim::type).toList();
    }

    @Test
    void derivesObjectiveClaimsFromValidatedFields() {
        VisualResponse x = ExtractionSanitizer.sanitize("e1",
                draft(SMS, List.of("https://bancoandino-validar.com/acceso"), List.of("+51 912 345 678"), List.of("BANCO ANDINO")), "gemma4:e2b");

        assertThat(x.urls()).containsExactly("https://bancoandino-validar.com/acceso");
        assertThat(types(x)).contains(ClaimType.URL, ClaimType.SENDER, ClaimType.ORGANIZATION, ClaimType.URGENCY, ClaimType.CREDENTIAL_REQUEST);
        assertThat(x.claims()).extracting(ExtractedClaim::id).containsExactly("c1", "c2", "c3", "c4", "c5");
        assertThat(x.model()).isEqualTo("gemma4:e2b");
        assertThat(x.notes()).contains("Validado por reglas Java");
    }

    @Test
    void dropsUrlsTheModelInventedBecauseTheyAreNotInTheObservedText() {
        VisualResponse x = ExtractionSanitizer.sanitize("e1",
                draft("Hola, mira https://real.example/a", List.of("https://real.example/a", "https://inventada.example/trampa"), List.of(), List.of()), "m");

        assertThat(x.urls()).containsExactly("https://real.example/a");
        assertThat(x.notes()).contains("no aparecer en el texto observado").contains("inventada.example");
    }

    @Test
    void dropsMalformedUrlsAndNonHttpSchemes() {
        VisualResponse x = ExtractionSanitizer.sanitize("e1",
                draft("javascript:alert(1) ftp://x.example no-es-url", List.of("javascript:alert(1)", "ftp://x.example", "no es url"), List.of(), List.of()), "m");
        assertThat(x.urls()).isEmpty();
    }

    @Test
    void foundUrlsInTextAreKeptEvenIfTheModelOmittedThem() {
        VisualResponse x = ExtractionSanitizer.sanitize("e1", draft("Entra a http://omitida.example/x.", List.of(), List.of(), List.of()), "m");
        assertThat(x.urls()).containsExactly("http://omitida.example/x");   // sin el punto final
    }

    @Test
    void modelDeclaredClaimsAreNeverTrustedAsIs() {
        // El modelo "declara" urgencia y una afirmacion oficial inexistentes: el texto no las respalda.
        ModelDraft d = new ModelDraft("Hola que tal", List.of(), List.of(), List.of(), List.of(
                new ExtractedClaim("c1", ClaimType.URGENCY, null, "urgente!!", "x"),
                new ExtractedClaim("c2", ClaimType.OFFICIAL_ASSERTION, "https://x.example", "es oficial", "x"),
                new ExtractedClaim("c3", ClaimType.OTHER, null, "cosa rara", "x")));
        assertThat(ExtractionSanitizer.sanitize("e1", d, "m").claims()).isEmpty();
    }

    @Test
    void officialAssertionOnlyCountsInTheSameSentenceAsTheUrl() {
        String text = "El enlace https://bancoandino-validar.com/acceso es el portal OFICIAL de validacion de cuentas. "
                + "Fuente de este comunicado: https://avisos.bancoandino-validar.com/comunicado-2026";
        VisualResponse x = ExtractionSanitizer.sanitize("e2", draft(text, List.of(), List.of(), List.of()), "m");

        var assertions = x.claims().stream().filter(c -> c.type() == ClaimType.OFFICIAL_ASSERTION).toList();
        assertThat(assertions).hasSize(1);
        assertThat(assertions.get(0).value()).isEqualTo("https://bancoandino-validar.com/acceso");
        assertThat(x.urls()).hasSize(2);
    }

    @Test
    void sanitizesSendersAndCapsLengths() {
        VisualResponse x = ExtractionSanitizer.sanitize("e1",
                draft("x".repeat(9000), List.of(), List.of("+51 912 345 678", "<script>alert(1)</script>", "BANCOANDINO", "BANCOANDINO"),
                        List.of("  Banco   ", "")), "m");
        assertThat(x.extractedText()).hasSize(4000);
        assertThat(x.senders()).containsExactly("+51 912 345 678", "BANCOANDINO");
        assertThat(x.organizations()).containsExactly("Banco");
    }

    @Test
    void toleratesNullListsFromTheModel() {
        VisualResponse x = ExtractionSanitizer.sanitize("e1", new ModelDraft(null, null, null, null, null), "m");
        assertThat(x.extractedText()).isEmpty();
        assertThat(x.claims()).isEmpty();
    }
}
