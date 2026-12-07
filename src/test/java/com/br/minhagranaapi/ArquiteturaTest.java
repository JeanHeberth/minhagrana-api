package com.br.minhagranaapi;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import org.springframework.data.repository.Repository;
import org.springframework.web.bind.annotation.RestController;

/** Regras da seção 6 do documento: controller não acessa repository e domínio não depende da web. */
@AnalyzeClasses(packages = "com.br.minhagranaapi", importOptions = ImportOption.DoNotIncludeTests.class)
class ArquiteturaTest {

    @ArchTest
    static final ArchRule controllerNaoAcessaRepository = noClasses()
            .that().areAnnotatedWith(RestController.class)
            .should().dependOnClassesThat().areAssignableTo(Repository.class)
            .allowEmptyShould(true)
            .because("regras de negócio ficam no serviço (seção 6)");

    @ArchTest
    static final ArchRule apiNaoAcessaPacoteRepository = noClasses()
            .that().resideInAPackage("..api..")
            .should().dependOnClassesThat().resideInAPackage("..repository..")
            .allowEmptyShould(true)
            .because("controllers só falam com serviços");

    @ArchTest
    static final ArchRule dominioNaoDependeDaWeb = noClasses()
            .that().resideInAPackage("..domain..")
            .should().dependOnClassesThat().resideInAnyPackage("org.springframework.web..", "..api..")
            .allowEmptyShould(true)
            .because("o domínio não conhece HTTP");
}
