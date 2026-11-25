package pe.devfest.scam.investigator;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;

class AgentArchitectureTest {

    private static JavaClasses classes;

    @BeforeAll
    static void load() {
        classes = new ClassFileImporter().withImportOption(new ImportOption.DoNotIncludeTests()).importPackages("pe.devfest.scam.investigator");
    }

    @Test
    void sentinel() {
        assertThat(classes.size()).isGreaterThan(20);
        for (String pkg : new String[] {".model", ".service", ".service.impl", ".tools", ".ai.impl", ".a2a", ".config"}) {
            assertThat(classes.stream().anyMatch(c -> c.getPackageName().endsWith(pkg))).as(pkg).isTrue();
        }
    }

    @Test
    void modelIsPureDomainLogic() {
        noClasses().that().resideInAPackage("..model..").should().dependOnClassesThat()
                .resideInAnyPackage("jakarta..", "io.a2a..", "dev.langchain4j..", "io.quarkus..", "org.eclipse..", "..service..", "..tools..", "..ai..", "..a2a..").check(classes);
    }

    @Test
    void externalSourcesAndModelsAreReachedThroughPorts() {
        noClasses().that().resideInAPackage("..service.impl..").should().dependOnClassesThat().resideInAnyPackage("dev.langchain4j..", "..ai.impl..").check(classes);
        noClasses().that().resideInAPackage("..tools..").should().dependOnClassesThat().resideInAnyPackage("..service.impl..", "..ai..", "dev.langchain4j..").check(classes);
        noClasses().that().resideInAPackage("..a2a..").should().dependOnClassesThat().resideInAnyPackage("..service.impl..", "..tools..", "..ai..", "dev.langchain4j..").check(classes);
        classes().that().implement(pe.devfest.scam.investigator.service.ReActPlannerPort.class).should().resideInAPackage("..ai.impl..").check(classes);
        classes().that().implement(pe.devfest.scam.investigator.service.SummaryModelPort.class).should().resideInAPackage("..ai.impl..").check(classes);
        classes().that().implement(pe.devfest.scam.investigator.service.OfficialRegistryPort.class)
                .or().implement(pe.devfest.scam.investigator.service.AdvisoryFeedPort.class)
                .or().implement(pe.devfest.scam.investigator.service.ClaimInvestigationUseCase.class).should().resideInAPackage("..service.impl..").check(classes);
    }

    @Test
    void a2aDoesNotLeakOutsideItsAdapterAndConfig() {
        noClasses().that().resideOutsideOfPackages("..a2a..", "..config..").should().dependOnClassesThat().resideInAPackage("io.a2a..").check(classes);
    }

    @Test
    void timeComesFromAnInjectedClock() {
        noClasses().that().resideOutsideOfPackage("..config..").should().callMethod(Instant.class, "now").orShould().callMethod(Clock.class, "systemUTC")
                .orShould().callMethod(System.class, "currentTimeMillis").check(classes);
    }

    @Test
    void servicesDoNotNetworkOutsideTools() {
        // Nunca se navega a enlaces sospechosos: ninguna clase del agente usa clientes HTTP.
        noClasses().should().dependOnClassesThat().resideInAnyPackage("java.net.http..", "org.apache.http..", "okhttp3..", "io.vertx.core.http..").check(classes);
        noClasses().should().callMethod(java.net.URL.class, "openConnection").orShould().callMethod(java.net.URL.class, "openStream").check(classes);
    }
}
