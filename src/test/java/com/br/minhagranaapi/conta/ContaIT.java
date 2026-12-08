package com.br.minhagranaapi.conta;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.data.mongodb.core.query.Query.query;

import com.br.minhagranaapi.TestcontainersConfiguration;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.bson.Document;
import org.bson.types.Decimal128;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** HU-08 Gerenciar contas (MG-49). Os nomes citam os cenários do card de teste MG-50. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class ContaIT {

    private static final String SENHA = "SenhaDeTeste123";
    private static final String CONTAS = "/api/v1/contas";
    private static final String NUBANK = """
            {"nome":"  Nubank  ","tipo":"CORRENTE","saldoInicial":1500.00,"cor":"#12805C"}
            """;

    private final HttpClient http = HttpClient.newHttpClient();
    private final JsonMapper json = new JsonMapper();

    @LocalServerPort
    private int porta;

    @Autowired
    private MongoTemplate mongo;

    @Test
    @DisplayName("MG-49 / TS-001 cria a conta com saldo atual igual ao inicial e a lista")
    void criaContaComSaldoAtualIgualAoInicial() throws Exception {
        var pessoa = cadastrarEEntrar();

        var criacao = requisicao("POST", CONTAS, pessoa.access(), NUBANK);

        assertThat(criacao.statusCode()).isEqualTo(201);
        var conta = json.readTree(criacao.body());
        var id = conta.path("id").asString();
        assertThat(id).matches("^[0-9a-f]{24}$");
        assertThat(criacao.headers().firstValue("Location")).hasValueSatisfying(
                local -> assertThat(local).endsWith(CONTAS + "/" + id));
        assertThat(conta.path("nome").asString()).isEqualTo("Nubank");
        assertThat(conta.path("tipo").asString()).isEqualTo("CORRENTE");
        assertThat(conta.path("cor").asString()).isEqualTo("#12805C");
        assertThat(conta.path("arquivada").asBoolean()).isFalse();
        assertThat(conta.path("saldoInicial").decimalValue()).isEqualByComparingTo("1500.00");
        assertThat(conta.path("saldoAtual").decimalValue()).isEqualByComparingTo("1500.00");
        assertThat(conta.path("criadoEm").asString()).isNotBlank();
        assertThat(conta.has("usuarioId")).isFalse();

        var gravada = mongo.findOne(query(Criteria.where("_id").is(new ObjectId(id))), Document.class, "contas");
        assertThat(gravada.get("usuarioId")).isEqualTo(pessoa.id());
        assertThat(gravada.get("saldoInicial")).isEqualTo(new Decimal128(new BigDecimal("1500.00")));

        var lista = json.readTree(requisicao("GET", CONTAS, pessoa.access(), null).body());
        assertThat(lista.size()).isEqualTo(1);
        assertThat(lista.path(0).path("id").asString()).isEqualTo(id);
        assertThat(lista.path(0).path("saldoAtual").decimalValue()).isEqualByComparingTo("1500.00");

        var detalhe = requisicao("GET", CONTAS + "/" + id, pessoa.access(), null);
        assertThat(detalhe.statusCode()).isEqualTo(200);
        assertThat(json.readTree(detalhe.body()).path("nome").asString()).isEqualTo("Nubank");
    }

    @Test
    @DisplayName("MG-49 / TS-002 saldo atual soma receitas e entradas pagas e subtrai despesas e saídas pagas (RN04)")
    void saldoAtualSegueRn04() throws Exception {
        var pessoa = cadastrarEEntrar();
        var outra = cadastrarEEntrar();
        var conta = criarConta(pessoa, "Conta corrente", "1000.00");
        var vizinha = criarConta(pessoa, "Poupança", "0");

        lancar(pessoa, conta, "RECEITA", "500.10", true);
        lancar(pessoa, conta, "RECEITA", "999.00", false);
        lancar(pessoa, conta, "DESPESA", "200.05", true);
        lancar(pessoa, conta, "DESPESA", "50.00", false);
        lancar(pessoa, conta, "TRANSFERENCIA_SAIDA", "100.00", true);
        lancar(pessoa, conta, "TRANSFERENCIA_ENTRADA", "30.50", true);
        lancar(pessoa, vizinha, "RECEITA", "7.00", true);
        lancar(outra, conta, "RECEITA", "10000.00", true);

        var detalhe = json.readTree(requisicao("GET", CONTAS + "/" + conta, pessoa.access(), null).body());
        assertThat(detalhe.path("saldoInicial").decimalValue()).isEqualByComparingTo("1000.00");
        assertThat(detalhe.path("saldoAtual").decimalValue()).isEqualByComparingTo("1230.55");

        var lista = json.readTree(requisicao("GET", CONTAS, pessoa.access(), null).body());
        assertThat(saldoNaLista(lista, conta)).isEqualByComparingTo("1230.55");
        assertThat(saldoNaLista(lista, vizinha)).isEqualByComparingTo("7.00");
    }

    @Test
    @DisplayName("MG-49 / TS-003 conta com lançamentos responde 409 ao excluir e pode ser arquivada (RN06)")
    void contaComLancamentosSoPodeSerArquivada() throws Exception {
        var pessoa = cadastrarEEntrar();
        var conta = criarConta(pessoa, "Carteira", "10");
        lancar(pessoa, conta, "DESPESA", "5.00", false);

        var exclusao = requisicao("DELETE", CONTAS + "/" + conta, pessoa.access(), null);
        assertThat(exclusao.statusCode()).isEqualTo(409);
        assertThat(json.readTree(exclusao.body()).path("detail").asString())
                .isEqualTo("A conta tem lançamentos e só pode ser arquivada.");
        assertThat(requisicao("GET", CONTAS + "/" + conta, pessoa.access(), null).statusCode()).isEqualTo(200);

        assertThat(requisicao("PATCH", CONTAS + "/" + conta + "/arquivar", pessoa.access(), null).statusCode())
                .isEqualTo(204);
        assertThat(ids(requisicao("GET", CONTAS, pessoa.access(), null))).doesNotContain(conta);
        assertThat(ids(requisicao("GET", CONTAS + "?incluirArquivadas=false", pessoa.access(), null)))
                .doesNotContain(conta);
        var comArquivadas = json.readTree(
                requisicao("GET", CONTAS + "?incluirArquivadas=true", pessoa.access(), null).body());
        assertThat(comArquivadas.size()).isEqualTo(1);
        assertThat(comArquivadas.path(0).path("arquivada").asBoolean()).isTrue();
        assertThat(comArquivadas.path(0).path("saldoAtual").decimalValue()).isEqualByComparingTo("10.00");

        assertThat(requisicao("PATCH", CONTAS + "/" + conta + "/arquivar", pessoa.access(), null).statusCode())
                .isEqualTo(204);
        assertThat(requisicao("PATCH", CONTAS + "/" + conta + "/desarquivar", pessoa.access(), null).statusCode())
                .isEqualTo(204);
        assertThat(ids(requisicao("GET", CONTAS, pessoa.access(), null))).contains(conta);
    }

    @Test
    @DisplayName("MG-49 / TS-003 conta sem lançamentos é excluída")
    void excluiContaSemLancamentos() throws Exception {
        var pessoa = cadastrarEEntrar();
        var conta = criarConta(pessoa, "Temporária", "0");

        assertThat(requisicao("DELETE", CONTAS + "/" + conta, pessoa.access(), null).statusCode()).isEqualTo(204);
        assertThat(requisicao("GET", CONTAS + "/" + conta, pessoa.access(), null).statusCode()).isEqualTo(404);
        assertThat(requisicao("DELETE", CONTAS + "/" + conta, pessoa.access(), null).statusCode()).isEqualTo(404);
    }

    @Test
    @DisplayName("MG-49 / TS-005 conta de outro usuário responde 404 em todas as operações (RN05)")
    void contaDeOutroUsuarioResponde404() throws Exception {
        var dono = cadastrarEEntrar();
        var intruso = cadastrarEEntrar();
        var conta = criarConta(dono, "Nubank", "100");
        var caminho = CONTAS + "/" + conta;
        var edicao = """
                {"nome":"Invadida","tipo":"POUPANCA","saldoInicial":0}
                """;

        var respostas = new ArrayList<HttpResponse<String>>();
        respostas.add(requisicao("GET", caminho, intruso.access(), null));
        respostas.add(requisicao("PUT", caminho, intruso.access(), edicao));
        respostas.add(requisicao("PUT", caminho, intruso.access(), "{\"nome\":\"\"}"));
        respostas.add(requisicao("PATCH", caminho + "/arquivar", intruso.access(), null));
        respostas.add(requisicao("PATCH", caminho + "/desarquivar", intruso.access(), null));
        respostas.add(requisicao("DELETE", caminho, intruso.access(), null));
        respostas.add(requisicao("GET", CONTAS + "/nao-e-um-id", intruso.access(), null));
        respostas.add(requisicao("PUT", CONTAS + "/nao-e-um-id", intruso.access(), edicao));
        respostas.add(requisicao("PATCH", CONTAS + "/nao-e-um-id/arquivar", intruso.access(), null));
        respostas.add(requisicao("DELETE", CONTAS + "/nao-e-um-id", intruso.access(), null));

        for (var resposta : respostas) {
            assertThat(resposta.statusCode()).as(resposta.request().method() + " " + resposta.request().uri())
                    .isEqualTo(404);
            assertThat(resposta.headers().firstValue("Content-Type")).hasValue("application/problem+json");
            assertThat(json.readTree(resposta.body()).path("type").asString())
                    .isEqualTo("https://minhagrana.dev/erros/não-encontrado");
        }
        assertThat(ids(requisicao("GET", CONTAS, intruso.access(), null))).isEmpty();

        var original = json.readTree(requisicao("GET", caminho, dono.access(), null).body());
        assertThat(original.path("nome").asString()).isEqualTo("Nubank");
        assertThat(original.path("arquivada").asBoolean()).isFalse();
    }

    @Test
    @DisplayName("MG-49 / TS-006 nome repetido do mesmo usuário responde 409")
    void nomeRepetidoResponde409() throws Exception {
        var pessoa = cadastrarEEntrar();
        var outra = cadastrarEEntrar();
        criarConta(pessoa, "Nubank", "0");
        var inter = criarConta(pessoa, "Inter", "0");

        var repetida = requisicao("POST", CONTAS, pessoa.access(), NUBANK);
        assertThat(repetida.statusCode()).isEqualTo(409);
        assertThat(json.readTree(repetida.body()).path("detail").asString()).isEqualTo("Já existe uma conta com este nome.");

        var edicao = requisicao("PUT", CONTAS + "/" + inter, pessoa.access(), """
                {"nome":"Nubank","tipo":"CORRENTE","saldoInicial":0}
                """);
        assertThat(edicao.statusCode()).isEqualTo(409);

        assertThat(requisicao("POST", CONTAS, outra.access(), NUBANK).statusCode()).isEqualTo(201);
    }

    @Test
    @DisplayName("MG-49 / TS-006 edita a conta e devolve o saldo atual")
    void editaConta() throws Exception {
        var pessoa = cadastrarEEntrar();
        var conta = criarConta(pessoa, "Nubank", "100");
        lancar(pessoa, conta, "RECEITA", "50.00", true);

        var resposta = requisicao("PUT", CONTAS + "/" + conta, pessoa.access(), """
                {"nome":" Cartão Nubank ","tipo":"CARTAO_CREDITO","saldoInicial":-300.5}
                """);

        assertThat(resposta.statusCode()).isEqualTo(200);
        var editada = json.readTree(resposta.body());
        assertThat(editada.path("id").asString()).isEqualTo(conta);
        assertThat(editada.path("nome").asString()).isEqualTo("Cartão Nubank");
        assertThat(editada.path("tipo").asString()).isEqualTo("CARTAO_CREDITO");
        assertThat(editada.path("cor").isMissingNode() || editada.path("cor").isNull()).isTrue();
        assertThat(editada.path("saldoInicial").decimalValue()).isEqualByComparingTo("-300.50");
        assertThat(editada.path("saldoAtual").decimalValue()).isEqualByComparingTo("-250.50");
    }

    @Test
    @DisplayName("MG-49 / TS-006 payload inválido responde 400 indicando o campo")
    void payloadInvalidoIndicaOCampo() throws Exception {
        var pessoa = cadastrarEEntrar();
        var conta = criarConta(pessoa, "Nubank", "0");

        campoInvalido(pessoa, "POST", CONTAS, "{\"tipo\":\"CORRENTE\",\"saldoInicial\":0}", "nome");
        campoInvalido(pessoa, "POST", CONTAS, "{\"nome\":\"   \",\"tipo\":\"CORRENTE\",\"saldoInicial\":0}", "nome");
        campoInvalido(pessoa, "POST", CONTAS,
                "{\"nome\":\"" + "a".repeat(61) + "\",\"tipo\":\"CORRENTE\",\"saldoInicial\":0}", "nome");
        campoInvalido(pessoa, "POST", CONTAS, "{\"nome\":\"A\",\"saldoInicial\":0}", "tipo");
        campoInvalido(pessoa, "POST", CONTAS, "{\"nome\":\"A\",\"tipo\":\"CREDITO\",\"saldoInicial\":0}", "tipo");
        campoInvalido(pessoa, "POST", CONTAS, "{\"nome\":\"A\",\"tipo\":\"CORRENTE\"}", "saldoInicial");
        campoInvalido(pessoa, "POST", CONTAS, "{\"nome\":\"A\",\"tipo\":\"CORRENTE\",\"saldoInicial\":10.123}",
                "saldoInicial");
        campoInvalido(pessoa, "POST", CONTAS, "{\"nome\":\"A\",\"tipo\":\"CORRENTE\",\"saldoInicial\":1000000000}",
                "saldoInicial");
        campoInvalido(pessoa, "POST", CONTAS, "{\"nome\":\"A\",\"tipo\":\"CORRENTE\",\"saldoInicial\":\"dez\"}",
                "saldoInicial");
        campoInvalido(pessoa, "POST", CONTAS,
                "{\"nome\":\"A\",\"tipo\":\"CORRENTE\",\"saldoInicial\":0,\"cor\":\"verde\"}", "cor");
        campoInvalido(pessoa, "PUT", CONTAS + "/" + conta, "{\"nome\":\"\",\"tipo\":\"CORRENTE\",\"saldoInicial\":0}",
                "nome");

        var limite = requisicao("POST", CONTAS, pessoa.access(), """
                {"nome":"%s","tipo":"INVESTIMENTO","saldoInicial":-999999999.99}
                """.formatted("b".repeat(60)));
        assertThat(limite.statusCode()).isEqualTo(201);
        assertThat(json.readTree(limite.body()).path("saldoAtual").decimalValue()).isEqualByComparingTo("-999999999.99");
        assertThat(ids(requisicao("GET", CONTAS, pessoa.access(), null))).hasSize(2);
    }

    @Test
    @DisplayName("MG-49 sem token ou com token inválido responde 401 em todas as operações")
    void exigeBearerEmTodasAsOperacoes() throws Exception {
        var id = new ObjectId().toHexString();
        var corpo = "{\"nome\":\"A\",\"tipo\":\"CORRENTE\",\"saldoInicial\":0}";
        for (var token : new String[] {null, "token-invalido"}) {
            assertThat(requisicao("GET", CONTAS, token, null).statusCode()).isEqualTo(401);
            assertThat(requisicao("POST", CONTAS, token, corpo).statusCode()).isEqualTo(401);
            assertThat(requisicao("GET", CONTAS + "/" + id, token, null).statusCode()).isEqualTo(401);
            assertThat(requisicao("PUT", CONTAS + "/" + id, token, corpo).statusCode()).isEqualTo(401);
            assertThat(requisicao("DELETE", CONTAS + "/" + id, token, null).statusCode()).isEqualTo(401);
            assertThat(requisicao("PATCH", CONTAS + "/" + id + "/arquivar", token, null).statusCode()).isEqualTo(401);
            assertThat(requisicao("PATCH", CONTAS + "/" + id + "/desarquivar", token, null).statusCode()).isEqualTo(401);
        }
    }

    @Test
    @DisplayName("MG-49 Swagger publica as operações de contas com os ids do contrato")
    void swaggerPublicaOperacoesDeContas() throws Exception {
        var caminhos = json.readTree(requisicao("GET", "/v3/api-docs", null, null).body()).path("paths");

        assertThat(caminhos.path(CONTAS).path("get").path("operationId").asString()).isEqualTo("listarContas");
        assertThat(caminhos.path(CONTAS).path("post").path("operationId").asString()).isEqualTo("criarConta");
        assertThat(caminhos.path(CONTAS + "/{id}").path("get").path("operationId").asString()).isEqualTo("detalharConta");
        assertThat(caminhos.path(CONTAS + "/{id}").path("put").path("operationId").asString()).isEqualTo("editarConta");
        assertThat(caminhos.path(CONTAS + "/{id}").path("delete").path("operationId").asString()).isEqualTo("excluirConta");
        assertThat(caminhos.path(CONTAS + "/{id}/arquivar").path("patch").path("operationId").asString())
                .isEqualTo("arquivarConta");
        assertThat(caminhos.path(CONTAS + "/{id}/desarquivar").path("patch").path("operationId").asString())
                .isEqualTo("desarquivarConta");
        assertThat(caminhos.path(CONTAS).path("get").path("security").path(0).has("bearerAuth")).isTrue();
    }

    private void campoInvalido(ContaDeTeste pessoa, String metodo, String caminho, String corpo, String campo)
            throws Exception {
        var resposta = requisicao(metodo, caminho, pessoa.access(), corpo);
        assertThat(resposta.statusCode()).as(corpo).isEqualTo(400);
        var problema = json.readTree(resposta.body());
        assertThat(problema.path("type").asString()).isEqualTo("https://minhagrana.dev/erros/dados-inválidos");
        var campos = new ArrayList<String>();
        problema.path("erros").forEach(erro -> campos.add(erro.path("campo").asString()));
        assertThat(campos).as(corpo).contains(campo);
    }

    private String criarConta(ContaDeTeste pessoa, String nome, String saldoInicial) throws Exception {
        var resposta = requisicao("POST", CONTAS, pessoa.access(), """
                {"nome":"%s","tipo":"CORRENTE","saldoInicial":%s}
                """.formatted(nome, saldoInicial));
        assertThat(resposta.statusCode()).isEqualTo(201);
        return json.readTree(resposta.body()).path("id").asString();
    }

    /** Grava o lançamento direto no banco, no formato da seção 5.2, até existir a API de lançamentos (MG-57). */
    private void lancar(ContaDeTeste pessoa, String conta, String tipo, String valor, boolean pago) {
        mongo.insert(new Document("usuarioId", pessoa.id()).append("contaId", new ObjectId(conta))
                .append("categoriaId", null).append("tipo", tipo).append("descricao", tipo)
                .append("valor", new Decimal128(new BigDecimal(valor))).append("data", "2026-12-01")
                .append("pago", pago), "lancamentos");
    }

    private BigDecimal saldoNaLista(JsonNode lista, String id) {
        for (var conta : lista) {
            if (conta.path("id").asString().equals(id)) {
                return conta.path("saldoAtual").decimalValue();
            }
        }
        throw new AssertionError("Conta " + id + " fora da lista");
    }

    private List<String> ids(HttpResponse<String> resposta) throws Exception {
        assertThat(resposta.statusCode()).isEqualTo(200);
        var ids = new ArrayList<String>();
        json.readTree(resposta.body()).forEach(conta -> ids.add(conta.path("id").asString()));
        return ids;
    }

    private ContaDeTeste cadastrarEEntrar() throws Exception {
        var email = UUID.randomUUID() + "@example.invalid";
        var cadastro = requisicao("POST", "/api/v1/auth/cadastro", null, """
                {"nome":"Pessoa de Teste","email":"%s","senha":"%s"}
                """.formatted(email, SENHA));
        assertThat(cadastro.statusCode()).isEqualTo(201);
        var id = new ObjectId(json.readTree(cadastro.body()).path("id").asString());
        var login = requisicao("POST", "/api/v1/auth/login", null, """
                {"email":"%s","senha":"%s"}
                """.formatted(email, SENHA));
        assertThat(login.statusCode()).isEqualTo(200);
        return new ContaDeTeste(id, json.readTree(login.body()).path("accessToken").asString());
    }

    private HttpResponse<String> requisicao(String metodo, String caminho, String token, String corpo)
            throws Exception {
        var construtor = HttpRequest.newBuilder(URI.create("http://localhost:" + porta + caminho))
                .method(metodo, corpo == null ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString(corpo));
        if (corpo != null) {
            construtor.header("Content-Type", "application/json");
        }
        if (token != null) {
            construtor.header("Authorization", "Bearer " + token);
        }
        return http.send(construtor.build(), HttpResponse.BodyHandlers.ofString());
    }

    private record ContaDeTeste(ObjectId id, String access) {
    }
}
