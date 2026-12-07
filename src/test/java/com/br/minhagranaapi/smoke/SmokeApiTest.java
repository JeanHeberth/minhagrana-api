package com.br.minhagranaapi.smoke;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsStringIgnoringCase;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.startsWith;

import com.br.minhagranaapi.TestcontainersConfiguration;
import com.br.minhagranaapi.smoke.api.ApiV1;
import com.br.minhagranaapi.smoke.api.OperacaoApi;
import io.restassured.builder.RequestSpecBuilder;
import io.restassured.specification.RequestSpecification;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.yaml.snakeyaml.Yaml;

/**
 * QA-BE-01 (MG-28): smoke test da API, valida o BE-01 (MG-27) da HU-01.
 * TS-005 (endpoint protegido sem token → 401) fica para quando a autenticação da HU-02 existir.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class SmokeApiTest {

    private static final String PROBLEM_JSON = "application/problem+json";
    private static final String ERROS = "https://minhagrana.dev/erros/";

    @LocalServerPort
    private int porta;

    private OperacaoApi operacao;
    private ApiV1 api;

    @BeforeEach
    void configurar() {
        RequestSpecification base = new RequestSpecBuilder()
                .setBaseUri("http://localhost")
                .setPort(porta)
                .build();
        operacao = new OperacaoApi(base);
        api = new ApiV1(base);
    }

    @Test
    @DisplayName("MG-28 / TS-001 GET /actuator/health responde 200 com status UP")
    void healthResponde200ComStatusUp() {
        operacao.health().then()
                .statusCode(200)
                .body("status", equalTo("UP"));
    }

    @Test
    @DisplayName("MG-28 / TS-002 Swagger UI carrega")
    void swaggerUiCarrega() {
        operacao.swaggerUi().then()
                .statusCode(200)
                .contentType(startsWith("text/html"))
                .body(containsStringIgnoringCase("swagger-ui"));
    }

    @Test
    @DisplayName("MG-28 / TS-002 /v3/api-docs bate com o cabeçalho e as rotas de minhagrana-openapi.yaml")
    void apiDocsBateComOContrato() throws Exception {
        Map<String, Object> contrato = lerContrato();
        @SuppressWarnings("unchecked")
        Map<String, Object> info = (Map<String, Object>) contrato.get("info");
        @SuppressWarnings("unchecked")
        Map<String, Object> rotasDoContrato = (Map<String, Object>) contrato.get("paths");

        var resposta = operacao.apiDocs();
        resposta.then()
                .statusCode(200)
                .body("openapi", equalTo(contrato.get("openapi")))
                .body("info.title", equalTo(info.get("title")))
                .body("info.version", equalTo(info.get("version")));

        // Toda rota publicada pela API precisa existir no contrato (design first). Rotas só de teste ficam de fora.
        Map<String, Object> rotasGeradas = resposta.path("paths");
        assertThat(rotasGeradas.keySet())
                .filteredOn(rota -> !rota.startsWith(ApiV1.PREFIXO + "/teste-erros"))
                .map(rota -> rota.startsWith(ApiV1.PREFIXO) ? rota.substring(ApiV1.PREFIXO.length()) : rota)
                .allSatisfy(rota -> assertThat(rotasDoContrato).containsKey(rota));
    }

    @Test
    @DisplayName("MG-28 / TS-003 payload inválido responde 400 em Problem Details com a lista de erros")
    void payloadInvalidoResponde400ProblemDetails() {
        // Nenhum recurso de negócio recebe corpo ainda: usa o controller de teste ErrosDeTesteController.
        api.postJson("/teste-erros/validacao", "{\"descricao\":\"\",\"valor\":-1}").then()
                .statusCode(400)
                .contentType(startsWith(PROBLEM_JSON))
                .body("type", equalTo(ERROS + "dados-inválidos"))
                .body("title", equalTo("Dados inválidos"))
                .body("status", equalTo(400))
                .body("detail", notNullValue())
                .body("instance", equalTo(ApiV1.PREFIXO + "/teste-erros/validacao"))
                .body("erros.campo", containsInAnyOrder("descricao", "valor"));
    }

    @Test
    @DisplayName("MG-28 / TS-003 JSON malformado responde 400 em Problem Details")
    void jsonMalformadoResponde400ProblemDetails() {
        api.postJson("/teste-erros/validacao", "{\"descricao\":").then()
                .statusCode(400)
                .contentType(startsWith(PROBLEM_JSON))
                .body("type", equalTo(ERROS + "dados-inválidos"))
                .body("instance", equalTo(ApiV1.PREFIXO + "/teste-erros/validacao"));
    }

    @Test
    @DisplayName("MG-28 / TS-004 rota inexistente responde 404 em Problem Details")
    void rotaInexistenteResponde404ProblemDetails() {
        api.get("/rota-que-nao-existe").then()
                .statusCode(404)
                .contentType(startsWith(PROBLEM_JSON))
                .body("type", equalTo(ERROS + "não-encontrado"))
                .body("title", equalTo("Não encontrado"))
                .body("status", equalTo(404))
                .body("detail", notNullValue())
                .body("instance", equalTo(ApiV1.PREFIXO + "/rota-que-nao-existe"));
    }

    private static Map<String, Object> lerContrato() throws Exception {
        try (InputStream entrada = Files.newInputStream(Path.of("minhagrana-openapi.yaml"))) {
            return new Yaml().load(entrada);
        }
    }
}
