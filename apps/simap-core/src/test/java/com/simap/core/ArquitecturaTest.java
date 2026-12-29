package com.simap.core;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.Test;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

class ArquitecturaTest {

    private static final String DOMINIO = "com.simap.core.*.domain..";
    private static final String APLICACION = "com.simap.core.*.application..";
    private static final String INFRAESTRUCTURA = "com.simap.core.*.infrastructure..";
    private static final String INFRAESTRUCTURA_TRANSVERSAL = "com.simap.core.infrastructure..";
    private static final JavaClasses PRODUCCION = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackagesOf(SimapCoreApplication.class);

    @Test
    void cadaClasePerteneceAUnaCapaOALaInfraestructuraTransversalSalvoElArranque() {
        classes().that().doNotHaveFullyQualifiedName(SimapCoreApplication.class.getName())
                .should().resideInAnyPackage(DOMINIO, APLICACION, INFRAESTRUCTURA, INFRAESTRUCTURA_TRANSVERSAL)
                .allowEmptyShould(false)
                .check(PRODUCCION);
    }

    @Test
    void dominioSoloDependeDeJavaYDelDominio() {
        classes().that().resideInAPackage(DOMINIO)
                .should().onlyDependOnClassesThat().resideInAnyPackage("java..", DOMINIO)
                .allowEmptyShould(false)
                .check(PRODUCCION);
    }

    @Test
    void aplicacionSoloDependeDeJavaDelDominioYDeAplicacion() {
        classes().that().resideInAPackage(APLICACION)
                .should().onlyDependOnClassesThat().resideInAnyPackage("java..", DOMINIO, APLICACION)
                .allowEmptyShould(false)
                .check(PRODUCCION);
    }

    @Test
    void lecturasNoDependeDeRabbitMqSegunAdr0007() {
        noClasses().that().resideInAPackage("com.simap.core.lecturas..")
                .should().dependOnClassesThat().resideInAnyPackage(
                        "org.springframework.amqp..",
                        "org.springframework.integration.amqp..",
                        "com.rabbitmq..")
                .check(PRODUCCION);
    }
}
