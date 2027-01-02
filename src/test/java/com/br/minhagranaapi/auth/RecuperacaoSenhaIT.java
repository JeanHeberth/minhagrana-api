package com.br.minhagranaapi.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.br.minhagranaapi.RelogioDeReferencia;
import com.br.minhagranaapi.TestcontainersConfiguration;
import com.br.minhagranaapi.auth.email.CorreioDeRecuperacao;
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
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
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
import tools.jackson.databind.json.JsonMapper;

/** HU-06 ponta a ponta: pedido, link por e-mail, redefinição, uso único, expiração e revogação das sessões. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "minhagrana.auth.recuperacao.link-base=http://front.test/redefinir-senha?token=")
@Import({TestcontainersConfiguration.class, RecuperacaoSenhaIT.Configuracao.class})
class RecuperacaoSenhaIT {

    private static final String EMAIL = "qa-recuperacao@example.invalid";
    private static final String SENHA = "SenhaAntiga123";
    private static final String NOVA_SENHA = "SenhaNova456";
    private static final String LINK_BASE = "http://front.test/redefinir-senha?token=";

    private final HttpClient http = HttpClient.newHttpClient();
    private final JsonMapper json = new JsonMapper();

    @LocalServerPort
    private int porta;

    @Autowired
    private MongoTemplate mongo;

    @Autowired
    private CorreioCapturado correio;

    @Autowired
    private Relogio relogio;

    @BeforeEach
    void preparar() throws Exception {
        relogio.instante = RelogioDeReferencia.agora().truncatedTo(ChronoUnit.SECONDS);
        correio.enviados.clear();
        for (var colecao : List.of("usuarios", "refresh_tokens", "tokens_recuperacao", "tentativas_email_desconhecido")) {
            mongo.remove(new Query(), colecao);
        }
        assertThat(post("cadastro", """
                {"nome":"Pessoa de Teste","email":"%s","senha":"%s"}""".formatted(EMAIL, SENHA)).statusCode())
                .isEqualTo(201);
    }

    private HttpResponse<String> post(String rota, String corpo) throws Exception {
        return http.send(montarPost(rota, corpo), HttpResponse.BodyHandlers.ofString());
    }

    private HttpRequest montarPost(String rota, String corpo) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + porta + "/api/v1/auth/" + rota))
                .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(corpo)).build();
    }

    private HttpResponse<String> recuperar(String email) throws Exception {
        return post("recuperar-senha", "{\"email\":\"%s\"}".formatted(email));
    }

    private HttpResponse<String> redefinir(String token, String senha) throws Exception {
        return post("redefinir-senha", "{\"token\":\"%s\",\"novaSenha\":\"%s\"}".formatted(token, senha));
    }

    private HttpResponse<String> login(String senha) throws Exception {
        return post("login", "{\"email\":\"%s\",\"senha\":\"%s\"}".formatted(EMAIL, senha));
    }

    private String tokenDoUltimoEmail() {
        assertThat(correio.enviados).isNotEmpty();
        var link = correio.enviados.getLast()[2];
        assertThat(link).startsWith(LINK_BASE);
        return link.substring(LINK_BASE.length());
    }

    private String detalhe(HttpResponse<String> resposta) {
        return json.readTree(resposta.body()).path("detail").asString();
    }

    @Test
    void emailInexistenteResponde202SemGerarTokenNemEnviarEmail() throws Exception {
        var resposta = recuperar("ninguem@example.invalid");

        assertThat(resposta.statusCode()).isEqualTo(202);
        assertThat(resposta.body()).isEmpty();
        assertThat(correio.enviados).isEmpty();
        assertThat(mongo.count(new Query(), "tokens_recuperacao")).isZero();
    }

    @Test
    void emailCadastradoRecebeLinkETokenFicaSoComoHashPor30Minutos() throws Exception {
        var resposta = recuperar(EMAIL.toUpperCase(java.util.Locale.ROOT));

        assertThat(resposta.statusCode()).isEqualTo(202);
        assertThat(resposta.body()).isEmpty();
        assertThat(correio.enviados).singleElement().satisfies(email -> assertThat(email[0]).isEqualTo(EMAIL));
        var token = tokenDoUltimoEmail();
        var guardado = mongo.findAll(Document.class, "tokens_recuperacao").getFirst();
        assertThat(guardado.toJson()).doesNotContain(token);
        assertThat(guardado.getString("tokenHash")).matches("[0-9a-f]{64}");
        assertThat(guardado.getDate("expiraEm").toInstant()).isEqualTo(relogio.instant().plus(Duration.ofMinutes(30)));
    }

    @Test
    void redefineASenhaUmaVezSoERevogaTodasAsSessoes() throws Exception {
        var refresh = json.readTree(login(SENHA).body()).path("refreshToken").asString();
        recuperar(EMAIL);
        var token = tokenDoUltimoEmail();

        assertThat(redefinir(token, NOVA_SENHA).statusCode()).isEqualTo(204);

        assertThat(login(SENHA).statusCode()).isEqualTo(401);
        assertThat(login(NOVA_SENHA).statusCode()).isEqualTo(200);
        assertThat(post("refresh", "{\"refreshToken\":\"%s\"}".formatted(refresh)).statusCode()).isEqualTo(401);

        var reuso = redefinir(token, "OutraSenha789");
        assertThat(reuso.statusCode()).isEqualTo(400);
        assertThat(detalhe(reuso)).isEqualTo("Link inválido ou expirado");
        assertThat(login(NOVA_SENHA).statusCode()).isEqualTo(200);
    }

    @Test
    void senhaAcimaDoLimiteEmUtf8Responde400EPreservaOLink() throws Exception {
        recuperar(EMAIL);
        var token = tokenDoUltimoEmail();

        var resposta = redefinir(token, "A1" + "á".repeat(40));

        assertThat(resposta.statusCode()).isEqualTo(400);
        assertThat(detalhe(resposta)).contains("72 bytes em UTF-8");
        assertThat(redefinir(token, NOVA_SENHA).statusCode()).isEqualTo(204);
    }

    @Test
    void consumoConcorrenteDoMesmoLinkTemUmSucessoEUm400() throws Exception {
        recuperar(EMAIL);
        var token = tokenDoUltimoEmail();
        var corpo = "{\"token\":\"%s\",\"novaSenha\":\"%s\"}".formatted(token, NOVA_SENHA);
        var requisicao = montarPost("redefinir-senha", corpo);

        var primeira = http.sendAsync(requisicao, HttpResponse.BodyHandlers.ofString());
        var segunda = http.sendAsync(requisicao, HttpResponse.BodyHandlers.ofString());
        CompletableFuture.allOf(primeira, segunda).join();

        assertThat(List.of(primeira.join().statusCode(), segunda.join().statusCode()))
                .containsExactlyInAnyOrder(204, 400);
        var rejeitada = primeira.join().statusCode() == 400 ? primeira.join() : segunda.join();
        assertThat(detalhe(rejeitada)).isEqualTo("Link inválido ou expirado");
    }

    @Test
    void tokenExpiradoDepoisDe30MinutosResponde400() throws Exception {
        recuperar(EMAIL);
        var token = tokenDoUltimoEmail();
        relogio.avancar(Duration.ofMinutes(30));

        var resposta = redefinir(token, NOVA_SENHA);

        assertThat(resposta.statusCode()).isEqualTo(400);
        assertThat(detalhe(resposta)).isEqualTo("Link inválido ou expirado");
        assertThat(login(SENHA).statusCode()).isEqualTo(200);
    }

    @Test
    void tokenInventadoResponde400() throws Exception {
        var resposta = redefinir("x".repeat(43), NOVA_SENHA);

        assertThat(resposta.statusCode()).isEqualTo(400);
        assertThat(detalhe(resposta)).isEqualTo("Link inválido ou expirado");
    }

    @Test
    void redefinirInvalidaOsOutrosLinksPendentes() throws Exception {
        recuperar(EMAIL);
        var primeiro = tokenDoUltimoEmail();
        recuperar(EMAIL);
        var segundo = tokenDoUltimoEmail();

        assertThat(redefinir(segundo, NOVA_SENHA).statusCode()).isEqualTo(204);

        assertThat(redefinir(primeiro, "OutraSenha789").statusCode()).isEqualTo(400);
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class Configuracao {

        @Primary
        @Bean
        CorreioCapturado correioCapturado() {
            return new CorreioCapturado();
        }

        @Primary
        @Bean
        Relogio relogioDaRecuperacao() {
            return new Relogio();
        }
    }

    static class CorreioCapturado implements CorreioDeRecuperacao {

        final List<String[]> enviados = new CopyOnWriteArrayList<>();

        @Override
        public void enviarLink(String email, String nome, String link) {
            enviados.add(new String[]{email, nome, link});
        }
    }

    static class Relogio extends Clock {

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
            return this;
        }

        @Override
        public Instant instant() {
            return instante;
        }
    }
}
