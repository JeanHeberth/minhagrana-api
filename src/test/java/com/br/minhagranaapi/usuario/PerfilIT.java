package com.br.minhagranaapi.usuario;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.data.mongodb.core.query.Query.query;

import com.br.minhagranaapi.RelogioDeReferencia;
import com.br.minhagranaapi.TestcontainersConfiguration;
import com.br.minhagranaapi.shared.seguranca.HashSha256;
import com.br.minhagranaapi.usuario.repository.PerfilRepository;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.UUID;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class PerfilIT {

    private static final String SENHA = "SenhaDeTeste123";
    private static final String NOVA_SENHA = "OutraSenha123";
    private static final String PERFIL = "/api/v1/usuarios/me";
    private static final List<String> COLECOES = List.of("contas", "categorias", "lancamentos", "orcamentos",
            "refresh_tokens", "tokens_recuperacao");

    private final HttpClient http = HttpClient.newHttpClient();
    private final JsonMapper json = new JsonMapper();

    @LocalServerPort
    private int porta;

    @Autowired
    private MongoTemplate mongo;

    @MockitoSpyBean
    private PerfilRepository perfis;

    @Test
    void consultaEAlteraApenasONomeDaContaAutenticada() throws Exception {
        var pessoa = cadastrarEEntrar();
        var outra = cadastrarEEntrar();
        var consulta = requisicao("GET", PERFIL, pessoa.access(), null);
        assertThat(consulta.statusCode()).isEqualTo(200);
        assertThat(consulta.headers().firstValue("Cache-Control")).hasValue("no-store");
        assertThat(consulta.body()).doesNotContain("senhaHash");

        var inicial = json.readTree(consulta.body());
        assertThat(inicial.path("nome").asString()).isEqualTo("Pessoa de Teste");
        assertThat(inicial.path("email").asString()).isEqualTo(pessoa.email());
        var resposta = requisicao("PUT", PERFIL, pessoa.access(), """
                {"nome":"  Nome Atualizado  ","id":"%s","email":"%s"}
                """.formatted(outra.id(), outra.email()));
        assertThat(resposta.statusCode()).isEqualTo(200);
        var alterado = json.readTree(resposta.body());
        assertThat(alterado.path("nome").asString()).isEqualTo("Nome Atualizado");
        assertThat(alterado.path("email").asString()).isEqualTo(pessoa.email());
        assertThat(alterado.path("criadoEm")).isEqualTo(inicial.path("criadoEm"));
        assertThat(consultar(outra).path("nome").asString()).isEqualTo("Pessoa de Teste");
        assertThat(consultar(pessoa).path("nome").asString()).isEqualTo("Nome Atualizado");
    }

    @Test
    void trocaASenhaApenasComSenhaAtualCorretaEAplicaRn02() throws Exception {
        var pessoa = cadastrarEEntrar();
        assertThat(trocarSenha(pessoa, "SenhaErrada123", NOVA_SENHA).statusCode()).isEqualTo(400);
        assertThat(trocarSenha(pessoa, SENHA, "semNumeros").statusCode()).isEqualTo(400);
        assertThat(trocarSenha(pessoa, SENHA, "a1" + "á".repeat(40)).statusCode()).isEqualTo(400);
        assertThat(trocarSenha(pessoa, SENHA, NOVA_SENHA).statusCode()).isEqualTo(200);
        assertThat(login(pessoa.email(), SENHA).statusCode()).isEqualTo(401);
        assertThat(login(pessoa.email(), NOVA_SENHA).statusCode()).isEqualTo(200);
    }

    @Test
    void trocaDeSenhaDevolveNovoParDeTokensEMantemASessaoAtual() throws Exception {
        var pessoa = cadastrarEEntrar();
        var resposta = trocarSenha(pessoa, SENHA, NOVA_SENHA);
        assertThat(resposta.statusCode()).isEqualTo(200);
        assertThat(resposta.headers().firstValue("Cache-Control")).hasValue("no-store");
        var tokens = json.readTree(resposta.body());
        assertThat(tokens.path("accessToken").asString()).isNotBlank();
        assertThat(tokens.path("refreshToken").asString()).startsWith("rt_").isNotEqualTo(pessoa.refresh());
        assertThat(tokens.path("tokenType").asString()).isEqualTo("Bearer");
        assertThat(tokens.path("expiresIn").asInt()).isEqualTo(900);
        assertThat(resposta.headers().allValues("Set-Cookie")).anyMatch(
                c -> c.startsWith("refreshToken=" + tokens.path("refreshToken").asString()) && c.contains("HttpOnly"));
        assertThat(renovar(tokens.path("refreshToken").asString()).statusCode()).isEqualTo(200);
        assertThat(requisicao("GET", PERFIL, tokens.path("accessToken").asString(), null).statusCode()).isEqualTo(200);
    }

    @Test
    void trocaDeSenhaRevogaTodosOsRefreshTokensAnteriores() throws Exception {
        var pessoa = cadastrarEEntrar();
        var segundoLogin = json.readTree(login(pessoa.email(), SENHA).body()).path("refreshToken").asString();
        assertThat(trocarSenha(pessoa, SENHA, NOVA_SENHA).statusCode()).isEqualTo(200);
        assertThat(renovar(pessoa.refresh()).statusCode()).isEqualTo(401);
        assertThat(renovar(segundoLogin).statusCode()).isEqualTo(401);
        var novoLogin = login(pessoa.email(), NOVA_SENHA);
        assertThat(novoLogin.statusCode()).isEqualTo(200);
        assertThat(renovar(json.readTree(novoLogin.body()).path("refreshToken").asString()).statusCode())
                .isEqualTo(200);
    }

    @Test
    void senhaAtualErradaOuNovaInvalidaNaoRevogaNada() throws Exception {
        var pessoa = cadastrarEEntrar();
        assertThat(trocarSenha(pessoa, "SenhaErrada123", NOVA_SENHA).statusCode()).isEqualTo(400);
        assertThat(trocarSenha(pessoa, SENHA, "semNumeros").statusCode()).isEqualTo(400);
        assertThat(mongo.count(query(Criteria.where("usuarioId").is(pessoa.id()).and("revogadoEm").is(null)),
                "refresh_tokens")).isEqualTo(1);
        assertThat(renovar(pessoa.refresh()).statusCode()).isEqualTo(200);
    }

    @Test
    void validaCamposEExigeBearerNasQuatroOperacoes() throws Exception {
        var pessoa = cadastrarEEntrar();
        assertThat(requisicao("GET", PERFIL, null, null).statusCode()).isEqualTo(401);
        assertThat(requisicao("PUT", PERFIL, null, "{}").statusCode()).isEqualTo(401);
        assertThat(requisicao("PUT", PERFIL + "/senha", null, "{}").statusCode()).isEqualTo(401);
        assertThat(requisicao("DELETE", PERFIL, null, "{}").statusCode()).isEqualTo(401);
        assertThat(requisicao("PUT", PERFIL, pessoa.access(), "{\"nome\":\" a \"}").statusCode()).isEqualTo(400);
        assertThat(requisicao("PUT", PERFIL, pessoa.access(), "{}").statusCode()).isEqualTo(400);
        assertThat(requisicao("PUT", PERFIL + "/senha", pessoa.access(), "{}").statusCode()).isEqualTo(400);
        assertThat(requisicao("DELETE", PERFIL, pessoa.access(), "{}").statusCode()).isEqualTo(400);
    }

    @Test
    void excluiOsDadosDaContaEInvalidaSessoesSemAfetarOutrosUsuarios() throws Exception {
        var pessoa = cadastrarEEntrar();
        var outra = cadastrarEEntrar();
        popularDados(pessoa);
        popularDados(outra);
        var tentativa = HashSha256.calcular(pessoa.email());
        mongo.insert(new Document("_id", tentativa), "tentativas_email_desconhecido");
        long categoriasPadrao = mongo.count(query(Criteria.where("usuarioId").is(null)), "categorias");

        assertThat(excluir(pessoa, "SenhaErrada123").statusCode()).isEqualTo(400);
        verificarDados(pessoa, 1);
        var resposta = excluir(pessoa, SENHA);
        assertThat(resposta.statusCode()).isEqualTo(204);
        assertThat(resposta.headers().firstValue("Set-Cookie").orElseThrow()).contains("Max-Age=0", "Path=/api/v1/auth");

        verificarDados(pessoa, 0);
        verificarDados(outra, 1);
        assertThat(mongo.exists(query(Criteria.where("_id").is(tentativa)), "tentativas_email_desconhecido")).isFalse();
        assertThat(mongo.count(query(Criteria.where("usuarioId").is(null)), "categorias")).isEqualTo(categoriasPadrao);
        assertThat(requisicao("GET", PERFIL, pessoa.access(), null).statusCode()).isEqualTo(401);
        assertThat(requisicao("POST", "/api/v1/auth/refresh", null,
                json.writeValueAsString(new Document("refreshToken", pessoa.refresh()))).statusCode()).isEqualTo(401);
        assertThat(consultar(outra).path("email").asString()).isEqualTo(outra.email());
    }

    @Test
    void reverteTodasAsRemocoesSeAExclusaoFalharAntesDoCommit() throws Exception {
        var pessoa = cadastrarEEntrar();
        popularDados(pessoa);
        doAnswer(invocacao -> {
            invocacao.callRealMethod();
            throw new IllegalStateException("Falha simulada antes do commit.");
        }).when(perfis).removerConta(any());

        assertThat(excluir(pessoa, SENHA).statusCode()).isEqualTo(500);
        verificarDados(pessoa, 1);
        assertThat(consultar(pessoa).path("email").asString()).isEqualTo(pessoa.email());
    }

    @Test
    void swaggerPublicaOperacoesDePerfilComBearer() throws Exception {
        var resposta = requisicao("GET", "/v3/api-docs", null, null);
        assertThat(resposta.statusCode()).isEqualTo(200);
        var swagger = json.readTree(resposta.body());
        assertThat(swagger.path("components").path("securitySchemes").path("bearerAuth").path("scheme").asString())
                .isEqualTo("bearer");
        var caminhos = swagger.path("paths");
        assertThat(caminhos.path(PERFIL).path("get").path("security").path(0).has("bearerAuth")).isTrue();
        assertThat(caminhos.path(PERFIL).path("put").path("responses").has("200")).isTrue();
        assertThat(caminhos.path(PERFIL).path("delete").path("responses").has("204")).isTrue();
        assertThat(caminhos.path(PERFIL + "/senha").path("put").path("responses").has("200")).isTrue();
        assertThat(caminhos.path(PERFIL + "/senha").path("put").path("responses").has("204")).isFalse();
    }

    private void popularDados(ContaDeTeste pessoa) {
        for (var colecao : COLECOES) {
            // O refresh é criado no login. Os demais registros reproduzem a chave de posse (ObjectId).
            if (!colecao.equals("refresh_tokens")) {
                var documento = new Document("usuarioId", pessoa.id()).append("tokenHash", UUID.randomUUID().toString());
                if (colecao.equals("tokens_recuperacao")) {
                    documento.append("expiraEm", java.util.Date.from(RelogioDeReferencia.agora().plusSeconds(600)));
                }
                mongo.insert(documento, colecao);
            }
        }
    }

    private void verificarDados(ContaDeTeste pessoa, long quantidade) {
        assertThat(mongo.count(query(Criteria.where("_id").is(pessoa.id())), "usuarios")).isEqualTo(quantidade);
        for (var colecao : COLECOES) {
            assertThat(mongo.count(query(Criteria.where("usuarioId").is(pessoa.id())), colecao))
                    .as("documentos em %s", colecao).isEqualTo(quantidade);
        }
    }

    private ContaDeTeste cadastrarEEntrar() throws Exception {
        var email = UUID.randomUUID() + "@example.invalid";
        var cadastro = requisicao("POST", "/api/v1/auth/cadastro", null, """
                {"nome":"Pessoa de Teste","email":"%s","senha":"%s"}
                """.formatted(email, SENHA));
        assertThat(cadastro.statusCode()).isEqualTo(201);
        var id = new ObjectId(json.readTree(cadastro.body()).path("id").asString());
        var login = login(email, SENHA);
        assertThat(login.statusCode()).isEqualTo(200);
        var tokens = json.readTree(login.body());
        return new ContaDeTeste(id, email, tokens.path("accessToken").asString(), tokens.path("refreshToken").asString());
    }

    private JsonNode consultar(ContaDeTeste pessoa) throws Exception {
        var resposta = requisicao("GET", PERFIL, pessoa.access(), null);
        assertThat(resposta.statusCode()).isEqualTo(200);
        return json.readTree(resposta.body());
    }

    private HttpResponse<String> login(String email, String senha) throws Exception {
        return requisicao("POST", "/api/v1/auth/login", null, """
                {"email":"%s","senha":"%s"}
                """.formatted(email, senha));
    }

    private HttpResponse<String> trocarSenha(ContaDeTeste pessoa, String senhaAtual, String novaSenha) throws Exception {
        return requisicao("PUT", PERFIL + "/senha", pessoa.access(), """
                {"senhaAtual":"%s","novaSenha":"%s"}
                """.formatted(senhaAtual, novaSenha));
    }

    private HttpResponse<String> renovar(String refresh) throws Exception {
        return requisicao("POST", "/api/v1/auth/refresh", null, """
                {"refreshToken":"%s"}
                """.formatted(refresh));
    }

    private HttpResponse<String> excluir(ContaDeTeste pessoa, String senha) throws Exception {
        return requisicao("DELETE", PERFIL, pessoa.access(), """
                {"senha":"%s"}
                """.formatted(senha));
    }

    private HttpResponse<String> requisicao(String metodo, String caminho, String token, String corpo) throws Exception {
        var requisicao = HttpRequest.newBuilder(URI.create("http://localhost:" + porta + caminho));
        if (token != null) {
            requisicao.header("Authorization", "Bearer " + token);
        }
        if (corpo != null) {
            requisicao.header("Content-Type", "application/json");
        }
        return http.send(requisicao.method(metodo, corpo == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(corpo)).build(), HttpResponse.BodyHandlers.ofString());
    }

    private record ContaDeTeste(ObjectId id, String email, String access, String refresh) {
    }
}
