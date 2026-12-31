package com.br.minhagranaapi;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.CookieManager;
import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import tools.jackson.databind.json.JsonMapper;

/**
 * MG-233: com a API publicada em um contexto, o cookie de refresh precisa sair com o contexto no Path. O cliente
 * guarda os cookies e, como um navegador, só os envia às rotas que casam com o Path.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "server.servlet.context-path=" + CookieComContextoIT.CONTEXTO,
        "minhagrana.auth.cookie-seguro=false"})
@Import(TestcontainersConfiguration.class)
class CookieComContextoIT {

    static final String CONTEXTO = "/minhagrana-api";

    private static final String PATH = "Path=" + CONTEXTO + "/api/v1/auth;";
    private static final String SENHA_NOVA = "OutraSenhaDeTeste123";

    @LocalServerPort
    private int porta;

    private ClienteDaApi api;
    private String email;
    private String access;

    @BeforeEach
    void entrar() throws Exception {
        api = new ClienteDaApi(porta, CONTEXTO, HttpClient.newBuilder().cookieHandler(new CookieManager()).build());
        email = UUID.randomUUID() + "@example.invalid";
        assertThat(api.requisicao("POST", "/api/v1/auth/cadastro", null, """
                {"nome":"Pessoa de Teste","email":"%s","senha":"%s"}
                """.formatted(email, ClienteDaApi.SENHA)).statusCode()).isEqualTo(201);
        var login = api.requisicao("POST", "/api/v1/auth/login", null, """
                {"email":"%s","senha":"%s"}
                """.formatted(email, ClienteDaApi.SENHA));
        assertThat(login.statusCode()).isEqualTo(200);
        assertThat(cookie(login)).contains(PATH);
        access = new JsonMapper().readTree(login.body()).path("accessToken").asString();
    }

    @Test
    void cookieEEnviadoNoRefreshENoLogout() throws Exception {
        var renovacao = renovarSoComOCookie();
        assertThat(renovacao.statusCode()).isEqualTo(200);
        assertThat(cookie(renovacao)).contains(PATH);

        var logout = api.requisicao("POST", "/api/v1/auth/logout", null, null);
        assertThat(logout.statusCode()).isEqualTo(204);
        assertThat(cookie(logout)).contains("Max-Age=0", PATH);
        assertThat(renovarSoComOCookie().statusCode()).isEqualTo(401);
    }

    @Test
    void trocaDeSenhaEExclusaoDaContaUsamOMesmoPath() throws Exception {
        var troca = api.requisicao("PUT", "/api/v1/usuarios/me/senha", access, """
                {"senhaAtual":"%s","novaSenha":"%s"}
                """.formatted(ClienteDaApi.SENHA, SENHA_NOVA));
        assertThat(troca.statusCode()).isEqualTo(200);
        assertThat(cookie(troca)).contains(PATH);
        assertThat(renovarSoComOCookie().statusCode()).isEqualTo(200);

        var exclusao = api.requisicao("DELETE", "/api/v1/usuarios/me", access, """
                {"senha":"%s"}
                """.formatted(SENHA_NOVA));
        assertThat(exclusao.statusCode()).isEqualTo(204);
        assertThat(cookie(exclusao)).contains("Max-Age=0", PATH);
        assertThat(renovarSoComOCookie().statusCode()).isEqualTo(401);
    }

    private HttpResponse<String> renovarSoComOCookie() throws Exception {
        return api.requisicao("POST", "/api/v1/auth/refresh", null, null);
    }

    private static String cookie(HttpResponse<String> resposta) {
        return resposta.headers().firstValue("Set-Cookie").orElseThrow();
    }
}
