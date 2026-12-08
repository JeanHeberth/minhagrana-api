package com.br.minhagranaapi;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;

/**
 * Critérios de aceite da HU-01 (MG-8) com a aplicação subindo de verdade numa porta aleatória.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class OperacaoIT {

    private final HttpClient http = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    @LocalServerPort
    private int porta;

    private HttpResponse<String> get(String caminho) throws Exception {
        var requisicao = HttpRequest.newBuilder(URI.create("http://localhost:" + porta + caminho)).GET().build();
        return http.send(requisicao, HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void healthRespondeUpForaDoPrefixoDaApi() throws Exception {
        var resposta = get("/actuator/health");

        assertThat(resposta.statusCode()).isEqualTo(200);
        assertThat(resposta.body()).contains("\"status\":\"UP\"");
    }

    @Test
    void infoEPublico() throws Exception {
        assertThat(get("/actuator/info").statusCode()).isEqualTo(200);
    }

    @Test
    void metricasNoFormatoPrometheus() throws Exception {
        var resposta = get("/actuator/prometheus");

        assertThat(resposta.statusCode()).isEqualTo(200);
        assertThat(resposta.body()).contains("jvm_memory_used_bytes");
    }

    @Test
    void swaggerUiDisponivel() throws Exception {
        var resposta = get("/swagger-ui/index.html");

        assertThat(resposta.statusCode()).isEqualTo(200);
        assertThat(resposta.body()).containsIgnoringCase("swagger");
    }

    @Test
    void contratoOpenApiGeradoEmV3ApiDocs() throws Exception {
        var resposta = get("/v3/api-docs");

        assertThat(resposta.statusCode()).isEqualTo(200);
        assertThat(resposta.body()).contains("\"openapi\":\"3.1.0\"").contains("MinhaGrana API");
    }

    @Test
    void rotaDaApiSemBearerRespondeProblemDetails() throws Exception {
        var resposta = get("/api/v1/rota-que-nao-existe");

        assertThat(resposta.statusCode()).isEqualTo(401);
        assertThat(resposta.headers().firstValue("Content-Type")).hasValueSatisfying(
                tipo -> assertThat(tipo).startsWith("application/problem+json"));
        assertThat(resposta.body())
                .contains("\"status\":401")
                .contains("\"title\":\"Não autenticado\"")
                .contains("\"instance\":\"/api/v1/rota-que-nao-existe\"");
    }

    @Test
    void respostaDevolveTraceId() throws Exception {
        var resposta = get("/actuator/health");

        assertThat(resposta.headers().firstValue("X-Trace-Id")).isPresent();
    }
}
