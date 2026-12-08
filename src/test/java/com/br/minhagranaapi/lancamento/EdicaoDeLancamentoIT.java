package com.br.minhagranaapi.lancamento;

import static org.assertj.core.api.Assertions.assertThat;

import com.br.minhagranaapi.ClienteDaApi;
import com.br.minhagranaapi.ClienteDaApi.Pessoa;
import com.br.minhagranaapi.TestcontainersConfiguration;
import java.math.BigDecimal;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** HU-12 Editar e excluir lançamento (MG-65). Os nomes citam os cenários do card de teste MG-66. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class EdicaoDeLancamentoIT {

    private static final String LANCAMENTOS = "/api/v1/lancamentos";

    private final JsonMapper json = new JsonMapper();

    @LocalServerPort
    private int porta;

    private ClienteDaApi api() {
        return new ClienteDaApi(porta);
    }

    private record Cenario(Pessoa pessoa, String nubank, String inter, String mercado, String salario, String lancamento) {
    }

    /** Duas contas com saldo inicial 1000 e uma despesa paga de 100 no Nubank. */
    private Cenario cenario() throws Exception {
        var pessoa = api().cadastrarEEntrar();
        var nubank = conta(pessoa, "Nubank");
        var inter = conta(pessoa, "Inter");
        var mercado = categoria(pessoa, "DESPESA", "Mercado");
        var salario = categoria(pessoa, "RECEITA", "Salário");
        var criacao = api().requisicao("POST", LANCAMENTOS, pessoa.access(), """
                {"tipo":"DESPESA","descricao":"Mercado","valor":100,"data":"2026-12-01","contaId":"%s","categoriaId":"%s"}
                """.formatted(nubank, mercado));
        assertThat(criacao.statusCode()).isEqualTo(201);
        return new Cenario(pessoa, nubank, inter, mercado, salario, json.readTree(criacao.body()).path("id").asString());
    }

    private static String corpo(String valor, String data, String conta, String categoria) {
        return """
                {"descricao":"  Feira  ","valor":%s,"data":"%s","contaId":"%s","categoriaId":"%s"}
                """.formatted(valor, data, conta, categoria);
    }

    @Test
    @DisplayName("MG-65 / TS-001 editar o valor responde 200 e recalcula o saldo")
    void editarValorRecalculaOSaldo() throws Exception {
        var c = cenario();
        assertThat(saldo(c.pessoa(), c.nubank())).isEqualByComparingTo("900.00");

        var resposta = editar(c, corpo("250.5", "2026-12-05", c.nubank(), c.mercado()));

        assertThat(resposta.statusCode()).isEqualTo(200);
        var editado = json.readTree(resposta.body());
        assertThat(editado.path("id").asString()).isEqualTo(c.lancamento());
        assertThat(editado.path("tipo").asString()).isEqualTo("DESPESA");
        assertThat(editado.path("descricao").asString()).isEqualTo("Feira");
        assertThat(editado.path("valor").decimalValue()).isEqualByComparingTo("250.50");
        assertThat(editado.path("data").asString()).isEqualTo("2026-12-05");
        assertThat(editado.path("conta").path("nome").asString()).isEqualTo("Nubank");
        assertThat(editado.path("categoria").path("nome").asString()).isEqualTo("Mercado");
        assertThat(saldo(c.pessoa(), c.nubank())).isEqualByComparingTo("749.50");
    }

    @Test
    @DisplayName("MG-65 / TS-002 trocar de conta recalcula os saldos das duas contas")
    void trocarDeContaRecalculaAsDuasContas() throws Exception {
        var c = cenario();

        var resposta = editar(c, corpo("100", "2026-12-01", c.inter(), c.mercado()));

        assertThat(resposta.statusCode()).isEqualTo(200);
        assertThat(json.readTree(resposta.body()).path("conta").path("id").asString()).isEqualTo(c.inter());
        assertThat(saldo(c.pessoa(), c.nubank())).isEqualByComparingTo("1000.00");
        assertThat(saldo(c.pessoa(), c.inter())).isEqualByComparingTo("900.00");
    }

    @Test
    @DisplayName("MG-65 / TS-003 excluir responde 204 e ajusta o saldo")
    void excluirAjustaOSaldo() throws Exception {
        var c = cenario();

        var resposta = api().requisicao("DELETE", LANCAMENTOS + "/" + c.lancamento(), c.pessoa().access(), null);

        assertThat(resposta.statusCode()).isEqualTo(204);
        assertThat(saldo(c.pessoa(), c.nubank())).isEqualByComparingTo("1000.00");
        assertThat(api().requisicao("DELETE", LANCAMENTOS + "/" + c.lancamento(), c.pessoa().access(), null).statusCode())
                .isEqualTo(404);
        var lista = json.readTree(api().requisicao("GET", LANCAMENTOS + "?inicio=2026-12-01&fim=2026-12-31",
                c.pessoa().access(), null).body());
        assertThat(lista.path("totalElements").asLong()).isZero();
    }

    @Test
    @DisplayName("MG-65 / TS-004 lançamento, conta ou categoria de outro usuário respondem 404 (RN05)")
    void outroUsuarioResponde404() throws Exception {
        var dona = cenario();
        var intrusa = cenario();
        var caminho = LANCAMENTOS + "/" + dona.lancamento();

        var respostas = new ArrayList<HttpResponse<String>>();
        respostas.add(api().requisicao("PUT", caminho, intrusa.pessoa().access(),
                corpo("1", "2026-12-01", intrusa.nubank(), intrusa.mercado())));
        respostas.add(api().requisicao("PUT", caminho, intrusa.pessoa().access(), "{\"descricao\":\"\"}"));
        respostas.add(api().requisicao("DELETE", caminho, intrusa.pessoa().access(), null));
        respostas.add(api().requisicao("PUT", LANCAMENTOS + "/" + intrusa.lancamento(), intrusa.pessoa().access(),
                corpo("1", "2026-12-01", dona.nubank(), intrusa.mercado())));
        var personalizada = json.readTree(api().requisicao("POST", "/api/v1/categorias", dona.pessoa().access(),
                "{\"nome\":\"Pets\",\"tipo\":\"DESPESA\"}").body()).path("id").asString();
        respostas.add(api().requisicao("PUT", LANCAMENTOS + "/" + intrusa.lancamento(), intrusa.pessoa().access(),
                corpo("1", "2026-12-01", intrusa.nubank(), personalizada)));
        respostas.add(api().requisicao("PUT", LANCAMENTOS + "/nao-e-um-id", intrusa.pessoa().access(),
                corpo("1", "2026-12-01", intrusa.nubank(), intrusa.mercado())));
        respostas.add(api().requisicao("DELETE", LANCAMENTOS + "/" + new ObjectId().toHexString(),
                intrusa.pessoa().access(), null));
        for (var resposta : respostas) {
            assertThat(resposta.statusCode()).as(resposta.request().method() + " " + resposta.request().uri())
                    .isEqualTo(404);
            assertThat(json.readTree(resposta.body()).path("type").asString())
                    .isEqualTo("https://minhagrana.dev/erros/não-encontrado");
        }
        assertThat(saldo(dona.pessoa(), dona.nubank())).isEqualByComparingTo("900.00");
        assertThat(saldo(intrusa.pessoa(), intrusa.nubank())).isEqualByComparingTo("900.00");
    }

    @Test
    @DisplayName("MG-65 / TS-005 payload inválido responde 400 com o campo correto")
    void payloadInvalido() throws Exception {
        var c = cenario();
        var casos = List.of(
                new String[] {"{\"valor\":1,\"data\":\"2026-12-01\",\"contaId\":\"%1$s\",\"categoriaId\":\"%2$s\"}", "descricao"},
                new String[] {"{\"descricao\":\" \",\"valor\":1,\"data\":\"2026-12-01\",\"contaId\":\"%1$s\",\"categoriaId\":\"%2$s\"}", "descricao"},
                new String[] {"{\"descricao\":\"" + "d".repeat(121) + "\",\"valor\":1,\"data\":\"2026-12-01\",\"contaId\":\"%1$s\",\"categoriaId\":\"%2$s\"}", "descricao"},
                new String[] {"{\"descricao\":\"A\",\"data\":\"2026-12-01\",\"contaId\":\"%1$s\",\"categoriaId\":\"%2$s\"}", "valor"},
                new String[] {"{\"descricao\":\"A\",\"valor\":0,\"data\":\"2026-12-01\",\"contaId\":\"%1$s\",\"categoriaId\":\"%2$s\"}", "valor"},
                new String[] {"{\"descricao\":\"A\",\"valor\":0.001,\"data\":\"2026-12-01\",\"contaId\":\"%1$s\",\"categoriaId\":\"%2$s\"}", "valor"},
                new String[] {"{\"descricao\":\"A\",\"valor\":1000000000,\"data\":\"2026-12-01\",\"contaId\":\"%1$s\",\"categoriaId\":\"%2$s\"}", "valor"},
                new String[] {"{\"descricao\":\"A\",\"valor\":1,\"contaId\":\"%1$s\",\"categoriaId\":\"%2$s\"}", "data"},
                new String[] {"{\"descricao\":\"A\",\"valor\":1,\"data\":\"1999-12-31\",\"contaId\":\"%1$s\",\"categoriaId\":\"%2$s\"}", "data"},
                new String[] {"{\"descricao\":\"A\",\"valor\":1,\"data\":\"2026-12-01\",\"categoriaId\":\"%2$s\"}", "contaId"},
                new String[] {"{\"descricao\":\"A\",\"valor\":1,\"data\":\"2026-12-01\",\"contaId\":\"xyz\",\"categoriaId\":\"%2$s\"}", "contaId"},
                new String[] {"{\"descricao\":\"A\",\"valor\":1,\"data\":\"2026-12-01\",\"contaId\":\"%1$s\"}", "categoriaId"});
        for (var caso : casos) {
            var corpo = caso[0].formatted(c.nubank(), c.mercado());
            var resposta = editar(c, corpo);
            assertThat(resposta.statusCode()).as(corpo).isEqualTo(400);
            assertThat(erros(resposta)).as(corpo).contains(caso[1]);
        }
        assertThat(saldo(c.pessoa(), c.nubank())).isEqualByComparingTo("900.00");
        assertThat(editar(c, corpo("999999999.99", "2000-01-01", c.nubank(), c.mercado())).statusCode()).isEqualTo(200);
    }

    @Test
    @DisplayName("MG-65 categoria de tipo diferente do lançamento responde 422 (RN09)")
    void categoriaDeOutroTipoResponde422() throws Exception {
        var c = cenario();

        var resposta = editar(c, corpo("100", "2026-12-01", c.nubank(), c.salario()));

        assertThat(resposta.statusCode()).isEqualTo(422);
        assertThat(json.readTree(resposta.body()).path("detail").asString())
                .isEqualTo("O tipo da categoria deve ser igual ao do lançamento.");
    }

    @Test
    @DisplayName("MG-65 sem token ou com token inválido responde 401")
    void exigeBearer() throws Exception {
        var id = new ObjectId().toHexString();
        for (var token : new String[] {null, "token-invalido"}) {
            assertThat(api().requisicao("PUT", LANCAMENTOS + "/" + id, token, "{}").statusCode()).isEqualTo(401);
            assertThat(api().requisicao("DELETE", LANCAMENTOS + "/" + id, token, null).statusCode()).isEqualTo(401);
        }
    }

    @Test
    @DisplayName("MG-65 Swagger publica editarLancamento e excluirLancamento")
    void swaggerPublicaOperacoes() throws Exception {
        var caminho = json.readTree(api().requisicao("GET", "/v3/api-docs", null, null).body())
                .path("paths").path(LANCAMENTOS + "/{id}");

        assertThat(caminho.path("put").path("operationId").asString()).isEqualTo("editarLancamento");
        assertThat(caminho.path("delete").path("operationId").asString()).isEqualTo("excluirLancamento");
    }

    private HttpResponse<String> editar(Cenario c, String corpo) throws Exception {
        return api().requisicao("PUT", LANCAMENTOS + "/" + c.lancamento(), c.pessoa().access(), corpo);
    }

    private List<String> erros(HttpResponse<String> resposta) throws Exception {
        var problema = json.readTree(resposta.body());
        assertThat(problema.path("type").asString()).isEqualTo("https://minhagrana.dev/erros/dados-inválidos");
        var campos = new ArrayList<String>();
        problema.path("erros").forEach(erro -> campos.add(erro.path("campo").asString()));
        return campos;
    }

    private BigDecimal saldo(Pessoa pessoa, String conta) throws Exception {
        var resposta = api().requisicao("GET", "/api/v1/contas/" + conta, pessoa.access(), null);
        assertThat(resposta.statusCode()).isEqualTo(200);
        return json.readTree(resposta.body()).path("saldoAtual").decimalValue();
    }

    private String conta(Pessoa pessoa, String nome) throws Exception {
        var resposta = api().requisicao("POST", "/api/v1/contas", pessoa.access(), """
                {"nome":"%s","tipo":"CORRENTE","saldoInicial":1000}
                """.formatted(nome));
        assertThat(resposta.statusCode()).isEqualTo(201);
        return json.readTree(resposta.body()).path("id").asString();
    }

    private String categoria(Pessoa pessoa, String tipo, String nome) throws Exception {
        var resposta = api().requisicao("GET", "/api/v1/categorias?tipo=" + tipo, pessoa.access(), null);
        for (JsonNode categoria : json.readTree(resposta.body())) {
            if (categoria.path("nome").asString().equals(nome)) {
                return categoria.path("id").asString();
            }
        }
        throw new AssertionError("Categoria padrão " + nome + " não encontrada");
    }
}
