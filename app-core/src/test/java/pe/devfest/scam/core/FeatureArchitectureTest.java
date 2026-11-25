package pe.devfest.scam.core;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;

/**
 * Garantias que los agentes Lumen y Nexo ya tenian en sus modulos y que se conservan al integrarlos en Core
 * (las reglas generales de Core estan en {@link ArchitectureRulesTest}).
 */
class FeatureArchitectureTest {

    private static JavaClasses extraction;
    private static JavaClasses verification;

    @BeforeAll
    static void importClasses() {
        var importer = new ClassFileImporter().withImportOption(new ImportOption.DoNotIncludeTests());
        extraction = importer.importPackages("pe.devfest.scam.core.extraction");
        verification = importer.importPackages("pe.devfest.scam.core.verification");
    }

    @Test
    void sentinel() {
        assertThat(extraction.size()).isGreaterThan(5);
        assertThat(verification.size()).isGreaterThan(20);
    }

    @Test
    void domainModelsArePureLogic() {
        noClasses().that().resideInAPackage("..model..").should().dependOnClassesThat().resideInAnyPackage(
                "jakarta..", "io.a2a..", "dev.langchain4j..", "io.quarkus..", "org.eclipse..", "..service..", "..tools..", "..ai..").check(extraction);
        noClasses().that().resideInAPackage("..model..").should().dependOnClassesThat().resideInAnyPackage(
                "jakarta..", "io.a2a..", "dev.langchain4j..", "io.quarkus..", "org.eclipse..", "..service..", "..tools..", "..ai..").check(verification);
    }

    @Test
    void modelsAndSourcesAreReachedThroughPorts() {
        noClasses().that().resideInAPackage("..service.impl..").should().dependOnClassesThat().resideInAnyPackage("dev.langchain4j..", "..ai.impl..").check(extraction);
        noClasses().that().resideInAPackage("..service.impl..").should().dependOnClassesThat().resideInAnyPackage("dev.langchain4j..", "..ai.impl..").check(verification);
        noClasses().that().resideInAPackage("..tools..").should().dependOnClassesThat().resideInAnyPackage("..service.impl..", "..ai..", "dev.langchain4j..").check(verification);
    }

    /** El investigador analiza enlaces sospechosos sin visitarlos: ninguna de sus clases usa clientes HTTP. */
    @Test
    void neverNavigatesToSuspiciousLinks() {
        noClasses().should().dependOnClassesThat().resideInAnyPackage("java.net.http..", "org.apache.http..", "okhttp3..", "io.vertx.core.http..").check(verification);
    }

    @Test
    void timeComesFromAnInjectedClock() {
        for (JavaClasses classes : new JavaClasses[] {extraction, verification}) {
            noClasses().should().callMethod(Instant.class, "now").orShould().callMethod(Clock.class, "systemUTC").orShould().callMethod(System.class, "currentTimeMillis").check(classes);
        }
    }
}
