package pe.devfest.scam.core.verification.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import pe.devfest.scam.core.verification.model.DomainAnalyzer.Lookalike;

class DomainAnalyzerTest {

    private static final List<String> OFFICIAL = List.of("bancoandino.pe");

    @Test
    void extractsHostAndRegistrableDomain() {
        HostAnalysis h = DomainAnalyzer.analyze("https://validar.Banco-Andino.com.pe/acceso?x=1");
        assertThat(h.host()).isEqualTo("validar.banco-andino.com.pe");
        assertThat(h.registrableDomain()).isEqualTo("banco-andino.com.pe");   // sufijo de dos niveles
        assertThat(h.subdomainDepth()).isEqualTo(1);
        assertThat(DomainAnalyzer.analyze("bancoandino.pe").registrableDomain()).isEqualTo("bancoandino.pe");
    }

    @Test
    void officialDomainIsNeverALookalikeOfItself() {
        assertThat(DomainAnalyzer.lookalike(DomainAnalyzer.analyze("https://www.bancoandino.pe/validar"), OFFICIAL)).isEqualTo(Lookalike.NONE);
        assertThat(DomainAnalyzer.lookalike(DomainAnalyzer.analyze("https://app.bancoandino.pe"), OFFICIAL)).isEqualTo(Lookalike.NONE);
    }

    @Test
    void detectsEmbeddedOfficialName() {
        assertThat(DomainAnalyzer.lookalike(DomainAnalyzer.analyze("https://bancoandino-validar.com/acceso"), OFFICIAL)).isEqualTo(Lookalike.EMBEDS_OFFICIAL_NAME);
        // El nombre oficial aparece como subdominio de OTRO dominio registrable.
        assertThat(DomainAnalyzer.lookalike(DomainAnalyzer.analyze("https://bancoandino.pe.validacion-segura.top/login"), OFFICIAL)).isEqualTo(Lookalike.EMBEDS_OFFICIAL_NAME);
    }

    @Test
    void detectsSimilarSpellings() {
        assertThat(DomainAnalyzer.lookalike(DomainAnalyzer.analyze("https://bancoandlno.com"), OFFICIAL)).isEqualTo(Lookalike.SIMILAR_SPELLING);
        assertThat(DomainAnalyzer.lookalike(DomainAnalyzer.analyze("https://panaderia-lola.com"), OFFICIAL)).isEqualTo(Lookalike.NONE);
    }

    @Test
    void flagsObfuscationTechniques() {
        assertThat(DomainAnalyzer.analyze("http://192.0.2.10/login").ipLiteral()).isTrue();
        assertThat(DomainAnalyzer.analyze("https://xn--bancoandno-j9a.com").punycode()).isTrue();
        assertThat(DomainAnalyzer.analyze("https://bit.ly/abc").shortener()).isTrue();
        assertThat(DomainAnalyzer.analyze("https://pagos.top/x").riskyTld()).isTrue();
        assertThat(DomainAnalyzer.analyze("http://sitio.example").insecureScheme()).isTrue();
        assertThat(DomainAnalyzer.analyze("https://banco.pe@evil.example/").userInfo()).isTrue();
        assertThat(DomainAnalyzer.analyze("https://a.b.c.d.example.com").indicators()).anyMatch(i -> i.contains("subdominios"));
    }

    @Test
    void ssrfGuardRejectsInternalTargets() {
        for (String host : List.of("localhost", "app.localhost", "127.0.0.1", "10.1.2.3", "172.16.0.9", "172.31.255.1", "192.168.1.1",
                "169.254.169.254", "0.0.0.0", "100.64.0.1", "[::1]", "nas.local", "db.internal")) {
            assertThat(DomainAnalyzer.isForbiddenTarget(host)).as(host).isTrue();
        }
        for (String host : List.of("example.com", "8.8.8.8", "172.32.0.1", "172.15.0.1", "191.168.1.1")) {
            assertThat(DomainAnalyzer.isForbiddenTarget(host)).as(host).isFalse();
        }
        assertThat(DomainAnalyzer.analyze("http://169.254.169.254/latest/meta-data").forbiddenTarget()).isTrue();
    }

    @Test
    void unparsableInputIsHandledWithoutThrowing() {
        HostAnalysis h = DomainAnalyzer.analyze("http://[invalid");
        assertThat(h.host()).isEmpty();
        assertThat(h.indicators()).isNotEmpty();
        assertThat(DomainAnalyzer.analyze(null).host()).isEmpty();
    }

    @Test
    void levenshteinBasics() {
        assertThat(DomainAnalyzer.levenshtein("bancoandino", "bancoandlno")).isEqualTo(1);
        assertThat(DomainAnalyzer.levenshtein("", "abc")).isEqualTo(3);
        assertThat(DomainAnalyzer.levenshtein("igual", "igual")).isZero();
    }
}
