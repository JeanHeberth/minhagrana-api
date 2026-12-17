package com.br.minhagranaapi.shared.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.br.minhagranaapi.ClienteDaApi;
import com.br.minhagranaapi.TestcontainersConfiguration;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
@TestPropertySource(properties = "minhagrana.auth.origens-permitidas=http://localhost:4200")
class CorsIT {

    private static final String ORIGEM = "http://localhost:4200";
    private static final String CSV = "/api/v1/relatorios/lancamentos.csv";
    private static final String CADASTRO = "/api/v1/auth/cadastro";

    private final HttpClient http = HttpClient.newHttpClient();

    @LocalServerPort
    private int porta;

    @Test
    void preflightDaOrigemPermitidaEhAceito() throws Exception {
        var resposta = enviar(base("OPTIONS", ORIGEM)
                .header("Access-Control-Request-Method", "POST")
                .header("Access-Control-Request-Headers", "content-type"));

        assertThat(resposta.statusCode()).isEqualTo(200);
        assertThat(resposta.headers().firstValue("Access-Control-Allow-Origin")).contains(ORIGEM);
        assertThat(resposta.headers().firstValue("Access-Control-Allow-Credentials")).contains("true");
    }

    @Test
    void postDaOrigemPermitidaNaoEhBloqueadoPorCors() throws Exception {
        var resposta = enviar(base("POST", ORIGEM).header("Content-Type", "application/json"));

        assertThat(resposta.statusCode()).isNotEqualTo(403);
        assertThat(resposta.headers().firstValue("Access-Control-Allow-Origin")).contains(ORIGEM);
    }

    @Test
    void origemNaoPermitidaContinuaBloqueada() throws Exception {
        var resposta = enviar(base("POST", "http://evil.example").header("Content-Type", "application/json"));

        assertThat(resposta.statusCode()).isEqualTo(403);
    }

    @Test
    void csvDeRelatoriosExpoeContentDispositionEMantemOsCabecalhosAtuais() throws Exception {
        var pessoa = new ClienteDaApi(porta).cadastrarEEntrar();

        var resposta = enviar(HttpRequest.newBuilder(URI.create("http://localhost:" + porta + CSV))
                .header("Origin", ORIGEM).header("Authorization", "Bearer " + pessoa.access()).GET());

        assertThat(resposta.statusCode()).isEqualTo(200);
        assertThat(resposta.headers().firstValue("Access-Control-Allow-Origin")).contains(ORIGEM);
        var expostos = resposta.headers().allValues("Access-Control-Expose-Headers").stream()
                .flatMap(valor -> java.util.Arrays.stream(valor.split(","))).map(String::strip).toList();
        assertThat(expostos).containsExactlyInAnyOrder("Retry-After", "Location", "X-Trace-Id", "Content-Disposition");
    }

    @Test
    void csvDeRelatoriosDeOrigemNaoPermitidaNaoRecebeCabecalhosCors() throws Exception {
        var pessoa = new ClienteDaApi(porta).cadastrarEEntrar();

        var resposta = enviar(HttpRequest.newBuilder(URI.create("http://localhost:" + porta + CSV))
                .header("Origin", "http://evil.example").header("Authorization", "Bearer " + pessoa.access()).GET());

        assertThat(resposta.statusCode()).isEqualTo(403);
        assertThat(resposta.headers().firstValue("Access-Control-Allow-Origin")).isEmpty();
        assertThat(resposta.headers().firstValue("Access-Control-Expose-Headers")).isEmpty();
    }

    private HttpRequest.Builder base(String metodo, String origem) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + porta + CADASTRO))
                .header("Origin", origem)
                .method(metodo, HttpRequest.BodyPublishers.noBody());
    }

    private HttpResponse<String> enviar(HttpRequest.Builder requisicao) throws Exception {
        return http.send(requisicao.build(), HttpResponse.BodyHandlers.ofString());
    }
}
