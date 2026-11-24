package pe.devfest.scam.visual;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;

/** Reglas de arquitectura del agente visual (puertos y adaptadores). */
class AgentArchitectureTest {

    private static JavaClasses classes;

    @BeforeAll
    static void load() {
        classes = new ClassFileImporter().withImportOption(new ImportOption.DoNotIncludeTests()).importPackages("pe.devfest.scam.visual");
    }

    @Test
    void sentinel() {
        assertThat(classes.size()).isGreaterThan(8);
        assertThat(classes.stream().anyMatch(c -> c.getPackageName().endsWith(".ai.impl"))).isTrue();
        assertThat(classes.stream().anyMatch(c -> c.getPackageName().endsWith(".a2a"))).isTrue();
    }

    @Test
    void modelHasNoFrameworkDependencies() {
        noClasses().that().resideInAPackage("..model..").should().dependOnClassesThat()
                .resideInAnyPackage("jakarta..", "io.a2a..", "dev.langchain4j..", "io.quarkus..", "org.eclipse..", "..service..", "..ai..", "..a2a..").check(classes);
    }

    @Test
    void modelsAreAccessedOnlyThroughPortInterfaces() {
        noClasses().that().resideInAPackage("..service.impl..").should().dependOnClassesThat().resideInAnyPackage("..ai.impl..", "dev.langchain4j..").check(classes);
        noClasses().that().resideInAPackage("..a2a..").should().dependOnClassesThat().resideInAnyPackage("..service.impl..", "..ai..", "dev.langchain4j..").check(classes);
        classes().that().implement(pe.devfest.scam.visual.service.EvidenceModelPort.class).should().resideInAPackage("..ai.impl..").check(classes);
    }

    @Test
    void a2aDoesNotLeakIntoServicesOrModel() {
        noClasses().that().resideOutsideOfPackages("..a2a..", "..config..").should().dependOnClassesThat().resideInAPackage("io.a2a..").check(classes);
    }

    @Test
    void usecaseImplementationsLiveInImpl() {
        classes().that().implement(pe.devfest.scam.visual.service.EvidenceExtractionUseCase.class).should().resideInAPackage("..service.impl..").check(classes);
    }
}
