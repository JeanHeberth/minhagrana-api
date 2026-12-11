package com.br.minhagranaapi.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doAnswer;

import com.br.minhagranaapi.TestcontainersConfiguration;
import com.br.minhagranaapi.auth.repository.SessaoRepository;
import com.br.minhagranaapi.shared.persistencia.TransacoesMongo;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/** MG-134: logins simultâneos da mesma conta disputam o documento do usuário. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class LoginConcorrenteIT {

    private static final String EMAIL = "qa-login-concorrente@example.invalid";
    private static final String SENHA = "SenhaDeTeste123";

    private final HttpClient http = HttpClient.newHttpClient();

    @LocalServerPort
    private int porta;

    @Autowired
    private MongoTemplate mongo;

    @Autowired
    private TransacoesMongo transacoes;

    @MockitoSpyBean
    private SessaoRepository sessoes;

    @BeforeEach
    void preparar() throws Exception {
        for (var colecao : new String[]{"usuarios", "refresh_tokens"}) {
            mongo.remove(new Query(), colecao);
        }
        var corpo = """
                {"nome":"Pessoa de Teste","email":"%s","senha":"%s"}
                """.formatted(EMAIL, SENHA);
        assertThat(http.send(requisicao("cadastro", corpo), HttpResponse.BodyHandlers.ofString()).statusCode())
                .isEqualTo(201);
    }

    @Test
    void loginAguardaOutraTransacaoQueSeguraOUsuario() throws Exception {
        var usuarioId = mongo.findAll(Document.class, "usuarios").getFirst().getObjectId("_id");
        var concorrente = new CompletableFuture<Void>();
        // A concorrente trava o usuário depois da contagem de tentativas, antes da emissão da sessão.
        doAnswer(chamada -> {
            var registrado = chamada.callRealMethod();
            segurarUsuario(usuarioId, Duration.ofMillis(200), concorrente);
            return registrado;
        }).when(sessoes).registrarTentativa(any(), anyInt(), any(), any());

        var resposta = http.send(login(), HttpResponse.BodyHandlers.ofString());
        concorrente.get(10, TimeUnit.SECONDS);

        assertThat(resposta.statusCode()).as(resposta.body()).isEqualTo(200);
    }

    @Test
    void loginsEmParaleloDaMesmaContaRespondemTodosComSucesso() {
        var status = new ArrayList<Integer>();
        for (int rodada = 0; rodada < 25; rodada++) {
            var respostas = new ArrayList<CompletableFuture<HttpResponse<String>>>();
            for (int i = 0; i < 4; i++) {
                respostas.add(http.sendAsync(login(), HttpResponse.BodyHandlers.ofString()));
            }
            respostas.forEach(resposta -> status.add(resposta.join().statusCode()));
        }

        assertThat(status).hasSize(100).containsOnly(200);
    }

    private void segurarUsuario(ObjectId usuarioId, Duration duracao, CompletableFuture<Void> fim)
            throws InterruptedException {
        var travado = new CountDownLatch(1);
        Thread.ofPlatform().start(() -> {
            try {
                transacoes.executar(() -> {
                    sessoes.serializarSessoes(usuarioId);
                    travado.countDown();
                    pausar(duracao);
                    return null;
                });
                fim.complete(null);
            } catch (RuntimeException erro) {
                fim.completeExceptionally(erro);
            }
        });
        assertThat(travado.await(10, TimeUnit.SECONDS)).isTrue();
    }

    private static void pausar(Duration duracao) {
        try {
            Thread.sleep(duracao);
        } catch (InterruptedException interrupcao) {
            throw new IllegalStateException(interrupcao);
        }
    }

    private HttpRequest login() {
        return requisicao("login", """
                {"email":"%s","senha":"%s"}
                """.formatted(EMAIL, SENHA));
    }

    private HttpRequest requisicao(String rota, String corpo) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + porta + "/api/v1/auth/" + rota))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(corpo)).build();
    }
}
