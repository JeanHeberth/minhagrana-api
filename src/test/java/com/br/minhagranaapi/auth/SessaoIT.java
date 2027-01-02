package com.br.minhagranaapi.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.br.minhagranaapi.RelogioDeReferencia;
import com.br.minhagranaapi.TestcontainersConfiguration;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.concurrent.CompletableFuture;
import org.bson.Document;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfiguration.class, SessaoIT.Configuracao.class})
class SessaoIT {

    private static final String EMAIL = "qa-sessao@example.invalid";
    private static final String OUTRO_EMAIL = "qa-outra-sessao@example.invalid";
    private static final String SENHA = "SenhaDeTeste123";
    private static final String SENHA_INCORRETA = "SenhaIncorreta123";

    private final HttpClient http = HttpClient.newHttpClient();
    private final JsonMapper json = new JsonMapper();

    @LocalServerPort
    private int porta;

    @Autowired
    private MongoTemplate mongo;

    @Autowired
    private JwtDecoder jwt;

    @Autowired
    private RelogioDeTeste relogio;

    @BeforeEach
    void preparar() throws Exception {
        relogio.instante = RelogioDeReferencia.agora().truncatedTo(ChronoUnit.SECONDS);
        for (var colecao : new String[]{"usuarios", "refresh_tokens", "tentativas_email_desconhecido"}) {
            mongo.remove(new Query(), colecao);
        }
        cadastrar(EMAIL);
    }

    @Test
    void emiteJwtRsaDeQuinzeMinutosERefreshDeSeteDiasEmCookieSeguro() throws Exception {
        var resposta = login(EMAIL.toUpperCase(java.util.Locale.ROOT), SENHA);
        var tokens = tokens(resposta);
        assertThat(tokens.path("expiresIn").asInt()).isEqualTo(900);
        assertThat(tokens.path("tokenType").asString()).isEqualTo("Bearer");
        assertThat(resposta.headers().firstValue("Cache-Control")).hasValue("no-store");
        assertThat(cookie(resposta)).contains("HttpOnly", "Secure", "SameSite=Strict", "Path=/api/v1/auth", "Max-Age=604800");

        var access = tokens.path("accessToken").asString();
        var decodificado = jwt.decode(access);
        assertThat(decodificado.getHeaders()).containsEntry("alg", "RS256");
        assertThat(decodificado.getExpiresAt()).isEqualTo(relogio.instant().plusSeconds(900));

        var guardado = mongo.findAll(Document.class, "refresh_tokens").getFirst();
        assertThat(guardado.getString("tokenHash")).matches("[0-9a-f]{64}");
        assertThat(guardado.toJson()).doesNotContain(tokens.path("refreshToken").asString());
        assertThat(guardado.getDate("expiraEm").toInstant()).isEqualTo(relogio.instant().plus(Duration.ofDays(7)));

        assertThat(acessoProtegido(access).statusCode()).isEqualTo(404);
        relogio.avancar(Duration.ofSeconds(900));
        assertThat(acessoProtegido(access).statusCode()).isEqualTo(401);
        assertThat(tokens(requisicao("refresh", null, cookie(resposta).split(";")[0], access))
                .path("accessToken").asString()).isNotEqualTo(access);
    }

    @Test
    void cincoErrosBloqueiamAContaPorQuinzeMinutosInclusiveComSenhaCorreta() throws Exception {
        for (int tentativa = 0; tentativa < 5; tentativa++) {
            assertThat(login(EMAIL, SENHA_INCORRETA).statusCode()).isEqualTo(401);
        }

        var bloqueio = login(EMAIL, SENHA);
        assertThat(bloqueio.statusCode()).isEqualTo(429);
        assertThat(bloqueio.headers().firstValue("Retry-After")).hasValue("900");
        relogio.avancar(Duration.ofMinutes(14).plusSeconds(59));
        assertThat(login(EMAIL, SENHA).headers().firstValue("Retry-After")).hasValue("1");
        relogio.avancar(Duration.ofSeconds(1));
        assertThat(login(EMAIL, SENHA_INCORRETA).statusCode()).isEqualTo(401);
        assertThat(login(EMAIL, SENHA).statusCode()).isEqualTo(200);
    }

    @Test
    void loginComSucessoReiniciaAContagemDeErros() throws Exception {
        for (int rodada = 0; rodada < 2; rodada++) {
            for (int tentativa = 0; tentativa < 4; tentativa++) {
                assertThat(login(EMAIL, SENHA_INCORRETA).statusCode()).isEqualTo(401);
            }
            assertThat(login(EMAIL, SENHA).statusCode()).isEqualTo(200);
        }
    }

    @Test
    void emailDesconhecidoRecebeOMesmoErroEOMesmoBloqueio() throws Exception {
        var detalhe = json.readTree(login(EMAIL, SENHA_INCORRETA).body()).path("detail").asString();
        for (int tentativa = 0; tentativa < 5; tentativa++) {
            var falha = login(OUTRO_EMAIL, SENHA_INCORRETA);
            assertThat(falha.statusCode()).isEqualTo(401);
            assertThat(json.readTree(falha.body()).path("detail").asString()).isEqualTo(detalhe);
        }
        assertThat(login(OUTRO_EMAIL, SENHA).statusCode()).isEqualTo(429);
        assertThat(mongo.findAll(Document.class, "tentativas_email_desconhecido")).singleElement()
                .satisfies(documento -> assertThat(documento.toJson()).doesNotContain(OUTRO_EMAIL));
    }

    @Test
    void reusoRevogaAsSessoesDaContaEPreservaAsDeOutra() throws Exception {
        cadastrar(OUTRO_EMAIL);
        var primeira = refresh(tokens(login(EMAIL, SENHA)));
        var segunda = refresh(tokens(login(EMAIL, SENHA)));
        var outra = refresh(tokens(login(OUTRO_EMAIL, SENHA)));
        var rotacionado = refresh(tokens(renovar(primeira)));

        assertThat(rotacionado).isNotEqualTo(primeira);
        assertThat(renovar(primeira).statusCode()).isEqualTo(401);
        assertThat(renovar(rotacionado).statusCode()).isEqualTo(401);
        assertThat(renovar(segunda).statusCode()).isEqualTo(401);
        assertThat(renovar(outra).statusCode()).isEqualTo(200);
    }

    @Test
    void logoutComCookieRevogaSomenteASessaoEApagaOCookie() throws Exception {
        var iniciada = login(EMAIL, SENHA);
        var refreshToken = refresh(tokens(iniciada));
        var outra = refresh(tokens(login(EMAIL, SENHA)));
        var resposta = requisicao("logout", null, cookie(iniciada).split(";")[0], null);

        assertThat(resposta.statusCode()).isEqualTo(204);
        assertThat(cookie(resposta)).contains("Max-Age=0", "Path=/api/v1/auth");
        assertThat(renovar(refreshToken).statusCode()).isEqualTo(401);
        assertThat(renovar(outra).statusCode()).isEqualTo(200);
    }

    @Test
    void rotacoesConcorrentesDoMesmoTokenNaoEmitemDuasSessoes() throws Exception {
        var original = refresh(tokens(login(EMAIL, SENHA)));
        var corpo = corpoRefresh(original);
        var primeira = http.sendAsync(montarRequisicao("refresh", corpo, null, null), HttpResponse.BodyHandlers.ofString());
        var segunda = http.sendAsync(montarRequisicao("refresh", corpo, null, null), HttpResponse.BodyHandlers.ofString());
        CompletableFuture.allOf(primeira, segunda).join();

        assertThat(new int[]{primeira.join().statusCode(), segunda.join().statusCode()})
                .containsExactlyInAnyOrder(200, 401);
        var sucesso = primeira.join().statusCode() == 200 ? primeira.join() : segunda.join();
        assertThat(renovar(refresh(tokens(sucesso))).statusCode()).isEqualTo(401);
    }

    @Test
    void refreshExpiradoNaoPodeSerRenovado() throws Exception {
        var token = refresh(tokens(login(EMAIL, SENHA)));
        relogio.avancar(Duration.ofDays(7));
        assertThat(renovar(token).statusCode()).isEqualTo(401);
        assertThat(requisicao("refresh", null, null, null).statusCode()).isEqualTo(401);
    }

    private void cadastrar(String email) throws Exception {
        var corpo = """
                {"nome":"Pessoa de Teste","email":"%s","senha":"%s"}
                """.formatted(email, SENHA);
        assertThat(requisicao("cadastro", corpo, null, null).statusCode()).isEqualTo(201);
    }

    private HttpResponse<String> login(String email, String senha) throws Exception {
        return requisicao("login", """
                {"email":"%s","senha":"%s"}
                """.formatted(email, senha), null, null);
    }

    private HttpResponse<String> renovar(String refresh) throws Exception {
        return requisicao("refresh", corpoRefresh(refresh), null, null);
    }

    private static String corpoRefresh(String refresh) {
        return """
                {"refreshToken":"%s"}
                """.formatted(refresh);
    }

    private static String refresh(JsonNode tokens) {
        return tokens.path("refreshToken").asString();
    }

    private JsonNode tokens(HttpResponse<String> resposta) {
        assertThat(resposta.statusCode()).isEqualTo(200);
        return json.readTree(resposta.body());
    }

    private static String cookie(HttpResponse<String> resposta) {
        return resposta.headers().firstValue("Set-Cookie").orElseThrow();
    }

    private HttpResponse<String> acessoProtegido(String access) throws Exception {
        var requisicao = HttpRequest.newBuilder(URI.create("http://localhost:" + porta + "/api/v1/rota-inexistente"))
                .header("Authorization", "Bearer " + access).GET().build();
        return http.send(requisicao, HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> requisicao(String rota, String corpo, String cookie, String access) throws Exception {
        return http.send(montarRequisicao(rota, corpo, cookie, access), HttpResponse.BodyHandlers.ofString());
    }

    private HttpRequest montarRequisicao(String rota, String corpo, String cookie, String access) {
        var requisicao = HttpRequest.newBuilder(URI.create("http://localhost:" + porta + "/api/v1/auth/" + rota));
        if (cookie != null) {
            requisicao.header("Cookie", cookie);
        }
        if (access != null) {
            requisicao.header("Authorization", "Bearer " + access);
        }
        return corpo == null ? requisicao.POST(HttpRequest.BodyPublishers.noBody()).build()
                : requisicao.header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(corpo)).build();
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class Configuracao {

        @Primary
        @Bean
        RelogioDeTeste relogioDaSessao() {
            return new RelogioDeTeste();
        }
    }

    static class RelogioDeTeste extends Clock {

        private volatile Instant instante = RelogioDeReferencia.agora();

        void avancar(Duration duracao) {
            instante = instante.plus(duracao);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zona) {
            return Clock.fixed(instante, zona);
        }

        @Override
        public Instant instant() {
            return instante;
        }
    }
}
