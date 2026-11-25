package pe.devfest.scam.core;

import static com.tngtech.archunit.base.DescribedPredicate.describe;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.Architectures.layeredArchitecture;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZonedDateTime;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;

/**
 * Reglas de arquitectura de app-core (MVC por funcionalidad con puertos y adaptadores), adaptadas a Spring MVC y a la inyeccion de Spring.
 * Las pruebas centinela garantizan que las reglas analizaron clases reales y no pasan "en vacio".
 */
class ArchitectureRulesTest {

    private static final String ROOT = "pe.devfest.scam.core";
    private static JavaClasses classes;

    @BeforeAll
    static void importClasses() {
        classes = new ClassFileImporter().withImportOption(new ImportOption.DoNotIncludeTests()).importPackages(ROOT);
    }

    // ------------------------------------------------------------------ centinelas

    @Test
    void sentinel_classesWereAnalyzed() {
        assertThat(classes.size()).as("clases importadas").isGreaterThan(100);
        assertThat(count("..model..")).as("clases en model").isGreaterThan(15);
        assertThat(count("..controller..")).as("clases en controller").isGreaterThanOrEqualTo(6);
        assertThat(count("..service")).as("clases en service").isGreaterThanOrEqualTo(8);
        assertThat(count("..service.impl..")).as("clases en service.impl").isGreaterThanOrEqualTo(6);
        assertThat(count("..repository")).as("puertos en repository").isGreaterThanOrEqualTo(5);
        assertThat(count("..repository.impl..")).as("adaptadores en repository.impl").isGreaterThanOrEqualTo(5);
        assertThat(count("..repository.entity..")).as("entidades JPA (una por tabla)").isEqualTo(7);
        assertThat(count("..a2a..")).as("adaptadores A2A").isGreaterThanOrEqualTo(1);
    }

    @Test
    void sentinel_everyFeatureModuleIsPresent() {
        for (String feature : new String[] {"casefile", "evidence", "investigation", "report", "common", "config"}) {
            assertThat(count("pe.devfest.scam.core." + feature + "..")).as("clases en " + feature).isGreaterThan(0);
        }
    }

    @Test
    void sentinel_aRuleThatShouldFailDoesFail() {
        // Comprueba que el motor realmente detecta violaciones: model SI depende de contracts, asi que esta regla debe fallar.
        var rule = noClasses().that().resideInAPackage("..model..").should().dependOnClassesThat().resideInAPackage("pe.devfest.scam.contracts..");
        org.junit.jupiter.api.Assertions.assertThrows(AssertionError.class, () -> rule.check(classes));
    }

    // ------------------------------------------------------------------ reglas

    /** 1. model no depende de frameworks, controladores, persistencia ni adaptadores externos. */
    @Test
    void model_hasNoFrameworkOrAdapterDependencies() {
        noClasses().that().resideInAPackage("..model..").should().dependOnClassesThat().resideInAnyPackage(
                "jakarta..", "org.springframework..", "io.a2a..", "org.hibernate..",
                "com.fasterxml..", "..controller..", "..repository..", "..service..", "..a2a..", "..dto..")
                .check(classes);
    }

    /** 2. service contiene solo interfaces (los tipos de nivel superior); las implementaciones van en service/impl. */
    @Test
    void service_containsOnlyInterfaces() {
        classes().that().resideInAPackage("..service").and().areTopLevelClasses().should().beInterfaces().check(classes);
    }

    /** 3. Las implementaciones de casos de uso y puertos viven en impl (o en el adaptador a2a). */
    @Test
    void implementationsOfPortsLiveInImplPackages() {
        classes().that().areNotInterfaces().and(describe("implementan un puerto de service o repository",
                (JavaClass c) -> c.getAllRawInterfaces().stream().anyMatch(i -> i.getPackageName().matches(".*\\.(service|repository)"))))
                .should().resideInAnyPackage("..impl..", "..a2a..").check(classes);
    }

    /** 4. Los controladores no acceden a repositorios, JPA ni modelos de IA. */
    @Test
    void controllers_doNotTouchPersistenceOrAi() {
        noClasses().that().resideInAPackage("..controller..").should().dependOnClassesThat().resideInAnyPackage(
                "..repository..", "jakarta.persistence..", "org.hibernate..", "org.springframework.ai..", "..ai..", "io.a2a..").check(classes);
    }

    /** 6. La implementacion del protocolo A2A no contamina servicios, modelo ni controladores. */
    @Test
    void a2aIsConfinedToItsAdapter() {
        noClasses().that().resideOutsideOfPackage("..a2a..").should().dependOnClassesThat().resideInAPackage("io.a2a..").check(classes);
    }

    /** 7. Las entidades JPA solo existen en repository/entity y nada fuera de repository usa jakarta.persistence. */
    @Test
    void jpaEntitiesOnlyInRepositoryEntity() {
        classes().that().areAnnotatedWith(jakarta.persistence.Entity.class).should().resideInAPackage("..repository.entity..").check(classes);
        classes().that().resideInAPackage("..repository.entity..").should().beAnnotatedWith(jakarta.persistence.Entity.class).check(classes);
        noClasses().that().resideOutsideOfPackage("..repository..").should().dependOnClassesThat().resideInAPackage("jakarta.persistence..").check(classes);
    }

    /** 8. Los endpoints REST siguen la convencion *Controller y viven en controller. */
    @Test
    void restEndpointsFollowControllerConvention() {
        classes().that().areAnnotatedWith(org.springframework.web.bind.annotation.RestController.class).should().haveSimpleNameEndingWith("Controller")
                .andShould().resideInAPackage("..controller..").check(classes);
        classes().that().haveSimpleNameEndingWith("Controller").should().beAnnotatedWith(org.springframework.web.bind.annotation.RestController.class).check(classes);
    }

    /** 9. El tiempo se obtiene de un Clock inyectado (solo config puede crear el Clock). */
    @Test
    void timeComesFromInjectedClock() {
        noClasses().that().resideOutsideOfPackage("..config..").should().callMethod(Instant.class, "now")
                .orShould().callMethod(LocalDateTime.class, "now").orShould().callMethod(LocalDate.class, "now")
                .orShould().callMethod(OffsetDateTime.class, "now").orShould().callMethod(ZonedDateTime.class, "now")
                .orShould().callMethod(Clock.class, "systemUTC").orShould().callMethod(Clock.class, "systemDefaultZone")
                .orShould().callMethod(System.class, "currentTimeMillis").check(classes);
    }

    /** 10. No hay dependencias ciclicas entre funcionalidades. */
    @Test
    void noCyclesBetweenFeatures() {
        slices().matching(ROOT + ".(*)..").should().beFreeOfCycles().check(classes);
    }

    /** 11. Las dependencias apuntan hacia las abstracciones: capas y nadie referencia clases impl desde fuera. */
    @Test
    void dependenciesPointTowardsAbstractions() {
        layeredArchitecture().consideringOnlyDependenciesInLayers()
                .layer("Controller").definedBy("..controller..")
                .layer("Service").definedBy("..service..")
                .layer("Repository").definedBy("..repository..")
                .layer("Model").definedBy("..model..")
                .whereLayer("Controller").mayNotBeAccessedByAnyLayer()
                .whereLayer("Service").mayOnlyBeAccessedByLayers("Controller", "Service")
                .whereLayer("Repository").mayOnlyBeAccessedByLayers("Service", "Repository")
                .check(classes);
        noClasses().that().resideOutsideOfPackage("..impl..").should().dependOnClassesThat().resideInAPackage("..impl..").check(classes);
        noClasses().that().resideInAPackage("..model..").should().dependOnClassesThat(resideInAPackage("..impl..")).check(classes);
    }

    // ------------------------------------------------------------------ util

    private static long count(String pkg) {
        return classes.stream().filter(c -> resideInAPackage(pkg).test(c)).count();
    }
}
