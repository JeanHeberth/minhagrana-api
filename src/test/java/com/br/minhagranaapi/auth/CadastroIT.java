package com.br.minhagranaapi.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.br.minhagranaapi.TestcontainersConfiguration;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.bson.Document;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;

/** HU-04 ponta a ponta: HTTP real, MongoDB 8 em replica set e índice único das migrações. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
@ExtendWith(OutputCaptureExtension.class)
class CadastroIT {

    private final HttpClient http = HttpClient.newHttpClient();

    @LocalServerPort
    private int porta;

    @Autowired
    private MongoTemplate mongo;

    @BeforeEach
    void limparUsuarios() {
        mongo.remove(new Query(), "usuarios");
    }

    private HttpResponse<String> cadastrar(String nome, String email, String senha) throws Exception {
        var corpo = """
                {"nome":"%s","email":"%s","senha":"%s"}
                """.formatted(nome, email, senha);
        var requisicao = HttpRequest.newBuilder(URI.create("http://localhost:" + porta + "/api/v1/auth/cadastro"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(corpo))
                .build();
        return http.send(requisicao, HttpResponse.BodyHandlers.ofString());
    }

    private Document usuarioNoBanco(String email) {
        return mongo.findOne(Query.query(Criteria.where("email").is(email)), Document.class, "usuarios");
    }

    @Test
    void criaAContaEGravaSoOHashBcryptComCusto12() throws Exception {
        var resposta = cadastrar("Usuário Teste", "QA1@MinhaGrana.test", "Senha123");

        assertThat(resposta.statusCode()).isEqualTo(201);
        assertThat(resposta.headers().firstValue("Location")).hasValue("http://localhost:" + porta + "/api/v1/usuarios/me");
        assertThat(resposta.body()).contains("\"email\":\"qa1@minhagrana.test\"").doesNotContain("Senha123")
                .doesNotContain("senha");

        var gravado = usuarioNoBanco("qa1@minhagrana.test");
        assertThat(gravado).isNotNull();
        assertThat(gravado.toJson()).doesNotContain("Senha123");
        assertThat(gravado.getString("senhaHash")).startsWith("$2a$12$");
        assertThat(gravado.getInteger("tentativasLogin")).isZero();
        assertThat(gravado.get("criadoEm")).isNotNull();
    }

    @Test
    void emailRepetidoComOutrasMaiusculasResponde409() throws Exception {
        assertThat(cadastrar("Usuário Teste", "qa2@minhagrana.test", "Senha123").statusCode()).isEqualTo(201);

        var resposta = cadastrar("Outro Nome", "QA2@MINHAGRANA.TEST", "Outra456");

        assertThat(resposta.statusCode()).isEqualTo(409);
        assertThat(resposta.body()).contains("\"detail\":\"E-mail já cadastrado\"");
        assertThat(mongo.count(new Query(), "usuarios")).isEqualTo(1);
    }

    @Test
    void novoUsuarioJaEnxergaAsCategoriasPadrao() throws Exception {
        var resposta = cadastrar("Usuário Teste", "qa3@minhagrana.test", "Senha123");
        assertThat(resposta.statusCode()).isEqualTo(201);
        var id = usuarioNoBanco("qa3@minhagrana.test").getObjectId("_id");

        var visiveis = Query.query(new Criteria().orOperator(
                Criteria.where("usuarioId").isNull(), Criteria.where("usuarioId").is(id)));

        assertThat(mongo.count(visiveis, "categorias")).isEqualTo(18);
    }

    @Test
    void senhaEEmailNaoAparecemNoLog(CapturedOutput saida) throws Exception {
        cadastrar("Usuário Teste", "qa4@minhagrana.test", "SenhaSecreta9");
        cadastrar("Usuário Teste", "qa4@minhagrana.test", "SenhaSecreta9");

        assertThat(saida.getAll()).doesNotContain("SenhaSecreta9").doesNotContain("qa4@minhagrana.test");
    }
}
