package cn.gdeiassistant;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

@AnalyzeClasses(
        packages = "cn.gdeiassistant",
        importOptions = ImportOption.DoNotIncludeTests.class
)
class ArchitectureTest {

    @ArchTest
    static final ArchRule data_and_model_layers_should_not_depend_on_controller =
            noClasses()
                    .that().resideInAnyPackage(
                            "..mapper..",
                            "..repository..",
                            "..pojo..",
                            "..converter..",
                            "cn.gdeiassistant.common.."
                    )
                    .should().dependOnClassesThat().resideInAnyPackage("..controller..")
                    .because("Persistence, model, converter, and common layers must not depend on HTTP controllers");

    @ArchTest
    static final ArchRule service_layer_should_not_depend_on_controller =
            noClasses()
                    .that().resideInAnyPackage("..service..")
                    .should().dependOnClassesThat().resideInAnyPackage("..controller..")
                    .because("Service layer must not depend on HTTP controllers");

    @ArchTest
    static final ArchRule integration_and_scheduler_should_not_depend_on_controller =
            noClasses()
                    .that().resideInAnyPackage(
                            "cn.gdeiassistant.integration..",
                            "cn.gdeiassistant.scheduler.."
                    )
                    .should().dependOnClassesThat().resideInAnyPackage("..controller..")
                    .because("Integration clients and scheduled jobs must not depend on HTTP controllers");
}
