package io.calensync.app;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.Test;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

class HexagonalArchitectureTest {

    private final JavaClasses importedClasses = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("io.calensync");

    @Test
    void domainMustNotDependOnSpringOrAdapters() {
        noClasses()
                .that().resideInAPackage("..domain..")
                .should().dependOnClassesThat().resideInAnyPackage(
                        "org.springframework..",
                        "jakarta..",
                        "com.fasterxml..",
                        "..application..",
                        "..readapi..",
                        "..ingestion..",
                        "..mcp..",
                        "..infrastructure..",
                        "..app.."
                )
                .check(importedClasses);
    }

    @Test
    void applicationMustNotDependOnInboundOrOutboundAdapters() {
        noClasses()
                .that().resideInAPackage("..application..")
                .should().dependOnClassesThat().resideInAnyPackage(
                        "org.springframework..",
                        "jakarta..",
                        "..readapi..",
                        "..ingestion..",
                        "..mcp..",
                        "..infrastructure..",
                        "..app.."
                )
                .check(importedClasses);
    }
}
