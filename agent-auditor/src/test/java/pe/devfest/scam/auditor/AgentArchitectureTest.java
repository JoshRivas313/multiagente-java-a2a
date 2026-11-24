package pe.devfest.scam.auditor;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;

class AgentArchitectureTest {

    private static JavaClasses classes;

    @BeforeAll
    static void load() {
        classes = new ClassFileImporter().withImportOption(new ImportOption.DoNotIncludeTests()).importPackages("pe.devfest.scam.auditor");
    }

    @Test
    void sentinel() {
        assertThat(classes.size()).isGreaterThan(8);
        for (String pkg : new String[] {".model", ".service", ".service.impl", ".ai.impl", ".a2a", ".config"}) {
            assertThat(classes.stream().anyMatch(c -> c.getPackageName().endsWith(pkg))).as(pkg).isTrue();
        }
    }

    @Test
    void modelIsPureDomainLogic() {
        noClasses().that().resideInAPackage("..model..").should().dependOnClassesThat()
                .resideInAnyPackage("jakarta..", "io.a2a..", "dev.langchain4j..", "io.quarkus..", "org.eclipse..", "..service..", "..ai..", "..a2a..").check(classes);
    }

    @Test
    void modelsAreReachedThroughPorts() {
        noClasses().that().resideInAPackage("..service.impl..").should().dependOnClassesThat().resideInAnyPackage("dev.langchain4j..", "..ai.impl..").check(classes);
        noClasses().that().resideInAPackage("..a2a..").should().dependOnClassesThat().resideInAnyPackage("..service.impl..", "..ai..", "dev.langchain4j..").check(classes);
        classes().that().implement(pe.devfest.scam.auditor.service.ReActPlannerPort.class).should().resideInAPackage("..ai.impl..").check(classes);
        noClasses().that().resideInAPackage("..tools..").should().dependOnClassesThat().resideInAnyPackage("..service.impl..", "..ai..", "dev.langchain4j..").check(classes);
        classes().that().implement(pe.devfest.scam.auditor.service.AssessmentModelPort.class).should().resideInAPackage("..ai.impl..").check(classes);
        classes().that().implement(pe.devfest.scam.auditor.service.AuditUseCase.class).should().resideInAPackage("..service.impl..").check(classes);
    }

    @Test
    void a2aDoesNotLeakOutsideItsAdapterAndConfig() {
        noClasses().that().resideOutsideOfPackages("..a2a..", "..config..").should().dependOnClassesThat().resideInAPackage("io.a2a..").check(classes);
    }
}
