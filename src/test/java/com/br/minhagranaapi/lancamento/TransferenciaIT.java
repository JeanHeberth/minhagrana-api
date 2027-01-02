package com.br.minhagranaapi.lancamento;

import static org.assertj.core.api.Assertions.assertThat;

import com.br.minhagranaapi.ClienteDaApi;
import com.br.minhagranaapi.ClienteDaApi.Pessoa;
import com.br.minhagranaapi.RelogioDeReferencia;
import com.br.minhagranaapi.TestcontainersConfiguration;
import java.math.BigDecimal;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** HU-13 Transferência entre contas (MG-69). Os nomes citam os cenários do card de teste MG-70. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class TransferenciaIT {

    private static final String TRANSFERENCIAS = "/api/v1/transferencias";
    private static final String LANCAMENTOS = "/api/v1/lancamentos";
    private static final String HOJE_MAIS_5 = RelogioDeReferencia.hoje().plusYears(5).toString();

    private final JsonMapper json = new JsonMapper();

    @LocalServerPort
    private int porta;

    private ClienteDaApi api() {
        return new ClienteDaApi(porta);
    }

    private record Cenario(Pessoa pessoa, String nubank, String inter) {
    }

    /** Duas contas correntes com saldo inicial 1000. */
    private Cenario cenario() throws Exception {
        var pessoa = api().cadastrarEEntrar();
        return new Cenario(pessoa, api().criarConta(pessoa, "Nubank", "1000"), api().criarConta(pessoa, "Inter", "1000"));
    }

    private HttpResponse<String> transferir(Pessoa pessoa, String origem, String destino, String valor, String data,
            String descricao) throws Exception {
        var campoDescricao = descricao == null ? "" : ",\"descricao\":\"" + descricao + "\"";
        return api().requisicao("POST", TRANSFERENCIAS, pessoa.access(), """
                {"contaOrigemId":"%s","contaDestinoId":"%s","valor":%s,"data":"%s"%s}
                """.formatted(origem, destino, valor, data, campoDescricao));
    }

    private HttpResponse<String> transferir(Cenario c, String valor, String data, String descricao) throws Exception {
        return transferir(c.pessoa(), c.nubank(), c.inter(), valor, data, descricao);
    }

    private JsonNode corpo(HttpResponse<String> resposta) throws Exception {
        return json.readTree(resposta.body());
    }

    private BigDecimal saldo(Pessoa pessoa, String conta) throws Exception {
        var resposta = api().requisicao("GET", "/api/v1/contas/" + conta, pessoa.access(), null);
        assertThat(resposta.statusCode()).isEqualTo(200);
        return corpo(resposta).path("saldoAtual").decimalValue();
    }

    private int statusDoLancamento(Pessoa pessoa, String id) throws Exception {
        return api().requisicao("GET", LANCAMENTOS + "/" + id, pessoa.access(), null).statusCode();
    }

    private void arquivar(Pessoa pessoa, String conta) throws Exception {
        assertThat(api().requisicao("PATCH", "/api/v1/contas/" + conta + "/arquivar", pessoa.access(), null).statusCode())
                .isEqualTo(204);
    }

    @Test
    @DisplayName("MG-69 / TS-001 e TS-010 contas diferentes: 201, dois lados ligados, pagos, saldos ajustados")
    void criaOsDoisLadosLigados() throws Exception {
        var c = cenario();

        var resposta = transferir(c, "500.5", "2027-01-08", "Reserva");

        assertThat(resposta.statusCode()).isEqualTo(201);
        var transferencia = corpo(resposta);
        var saida = transferencia.path("saida");
        var entrada = transferencia.path("entrada");
        assertThat(saida.path("tipo").asString()).isEqualTo("TRANSFERENCIA_SAIDA");
        assertThat(saida.path("conta").path("id").asString()).isEqualTo(c.nubank());
        assertThat(entrada.path("tipo").asString()).isEqualTo("TRANSFERENCIA_ENTRADA");
        assertThat(entrada.path("conta").path("id").asString()).isEqualTo(c.inter());
        for (var lado : new JsonNode[] {saida, entrada}) {
            assertThat(lado.path("transferenciaId").asString()).isEqualTo(transferencia.path("id").asString());
            assertThat(lado.path("pago").asBoolean()).isTrue();
            assertThat(lado.path("observacao").isNull()).isTrue();
            assertThat(lado.path("categoria").isNull()).isTrue();
            assertThat(lado.path("valor").decimalValue()).isEqualByComparingTo("500.50");
            assertThat(lado.path("data").asString()).isEqualTo("2027-01-08");
            assertThat(lado.path("descricao").asString()).isEqualTo("Reserva");
        }
        assertThat(saldo(c.pessoa(), c.nubank())).isEqualByComparingTo("499.50");
        assertThat(saldo(c.pessoa(), c.inter())).isEqualByComparingTo("1500.50");
    }

    @Test
    @DisplayName("MG-69 / TS-004 e TS-006 DELETE pelo id da transferência exclui os dois lados; id alheio responde 404")
    void excluiOPar() throws Exception {
        var c = cenario();
        var criada = corpo(transferir(c, "70", "2026-12-04", null));
        var id = criada.path("id").asString();
        var alheia = cenario();
        var deOutra = corpo(transferir(alheia, "10", "2026-12-04", null)).path("id").asString();
        var comum = api().requisicao("POST", LANCAMENTOS, c.pessoa().access(), """
                {"tipo":"RECEITA","descricao":"Salário","valor":5,"data":"2026-12-01","contaId":"%s","categoriaId":"%s"}
                """.formatted(c.nubank(), api().categoriaPadrao(c.pessoa(), "RECEITA", "Salário")));
        assertThat(comum.statusCode()).isEqualTo(201);
        var idComum = corpo(comum).path("id").asString();

        for (var naoExcluivel : new String[] {new ObjectId().toHexString(), idComum, deOutra, "abc"}) {
            assertThat(api().requisicao("DELETE", TRANSFERENCIAS + "/" + naoExcluivel, c.pessoa().access(), null)
                    .statusCode()).as(naoExcluivel).isEqualTo(404);
        }
        assertThat(statusDoLancamento(c.pessoa(), idComum)).isEqualTo(200);
        assertThat(saldo(c.pessoa(), c.nubank())).isEqualByComparingTo("935.00");

        assertThat(api().requisicao("DELETE", TRANSFERENCIAS + "/" + id, c.pessoa().access(), null).statusCode())
                .isEqualTo(204);
        assertThat(statusDoLancamento(c.pessoa(), criada.path("saida").path("id").asString())).isEqualTo(404);
        assertThat(statusDoLancamento(c.pessoa(), criada.path("entrada").path("id").asString())).isEqualTo(404);
        assertThat(saldo(c.pessoa(), c.nubank())).isEqualByComparingTo("1005.00");
        assertThat(saldo(c.pessoa(), c.inter())).isEqualByComparingTo("1000.00");
        assertThat(api().requisicao("DELETE", TRANSFERENCIAS + "/" + id, c.pessoa().access(), null).statusCode())
                .isEqualTo(404);
        var daAlheia = corpo(api().requisicao("GET", LANCAMENTOS + "?inicio=2026-12-01&fim=2026-12-31",
                alheia.pessoa().access(), null));
        assertThat(statusDoLancamento(alheia.pessoa(), daAlheia.path("content").get(0).path("id").asString()))
                .isEqualTo(200);
    }

    @Test
    @DisplayName("MG-69 / TS-002, TS-003, TS-009 e TS-012 mesma conta e conta arquivada: 422; conta alheia: 404")
    void regrasDeNegocioEPropriedade() throws Exception {
        var c = cenario();
        var alheia = cenario();

        assertThat(transferir(c.pessoa(), c.nubank(), c.nubank(), "10", "2026-12-04", null).statusCode()).isEqualTo(422);
        assertThat(transferir(c.pessoa(), c.nubank(), c.inter(), "10", "2026-12-04", null).statusCode()).isEqualTo(201);

        arquivar(c.pessoa(), c.inter());
        assertThat(transferir(c, "10", "2026-12-04", null).statusCode()).isEqualTo(422);
        assertThat(transferir(c.pessoa(), c.inter(), c.nubank(), "10", "2026-12-04", null).statusCode()).isEqualTo(422);
        assertThat(transferir(c.pessoa(), c.inter(), c.inter(), "10", "2026-12-04", null).statusCode()).isEqualTo(422);
        assertThat(transferir(c.pessoa(), c.inter(), alheia.nubank(), "10", "2026-12-04", null).statusCode())
                .isEqualTo(404);
        assertThat(transferir(c.pessoa(), c.nubank(), alheia.nubank(), "10", "2026-12-04", null).statusCode())
                .isEqualTo(404);
        assertThat(transferir(c.pessoa(), new ObjectId().toHexString(), c.nubank(), "10", "2026-12-04", null)
                .statusCode()).isEqualTo(404);
        assertThat(saldo(c.pessoa(), c.nubank())).isEqualByComparingTo("990.00");
    }

    @Test
    @DisplayName("MG-69 / TS-012 corpo inválido responde 400 antes do 404; campo a campo")
    void corpoInvalidoVenceOs404() throws Exception {
        var c = cenario();
        var inexistente = new ObjectId().toHexString();

        var valorZero = transferir(c.pessoa(), inexistente, c.inter(), "0", "2026-12-04", null);
        assertThat(valorZero.statusCode()).isEqualTo(400);
        assertThat(api().camposComErro(valorZero)).containsExactly("valor");
        var dataFora = transferir(c.pessoa(), inexistente, c.inter(), "10", "1999-12-31", null);
        assertThat(api().camposComErro(dataFora)).containsExactly("data");
        var idRuim = transferir(c.pessoa(), "abc", c.inter(), "10", "2026-12-04", null);
        assertThat(api().camposComErro(idRuim)).containsExactly("contaOrigemId");
        var vazio = api().requisicao("POST", TRANSFERENCIAS, c.pessoa().access(), "{}");
        assertThat(api().camposComErro(vazio)).contains("contaOrigemId", "contaDestinoId", "valor", "data");
        var tresCasas = transferir(c, "10.001", "2026-12-04", null);
        assertThat(api().camposComErro(tresCasas)).containsExactly("valor");
        assertThat(transferir(c, "1000000000.00", "2026-12-04", null).statusCode()).isEqualTo(400);
        assertThat(transferir(c, "999999999.99", "2026-12-04", null).statusCode()).isEqualTo(201);
    }

    @Test
    @DisplayName("MG-69 / TS-007 data na RN14: mesma data nos dois lados, limites exatos 201, fora 400")
    void dataSegueARn14() throws Exception {
        var c = cenario();

        assertThat(transferir(c, "1", "2000-01-01", null).statusCode()).isEqualTo(201);
        assertThat(transferir(c, "1", HOJE_MAIS_5, null).statusCode()).isEqualTo(201);
        assertThat(transferir(c, "1", "1999-12-31", null).statusCode()).isEqualTo(400);
        var depois = transferir(c, "1", LocalDate.parse(HOJE_MAIS_5).plusDays(1).toString(), null);
        assertThat(api().camposComErro(depois)).containsExactly("data");
    }

    @Test
    @DisplayName("MG-69 / TS-008 qualquer tipo de conta e sem bloqueio por saldo insuficiente")
    void qualquerTipoDeContaESaldoNegativo() throws Exception {
        var c = cenario();
        var cartao = api().requisicao("POST", "/api/v1/contas", c.pessoa().access(), """
                {"nome":"Cartão","tipo":"CARTAO_CREDITO","saldoInicial":0}
                """);
        assertThat(cartao.statusCode()).isEqualTo(201);

        assertThat(transferir(c.pessoa(), c.nubank(), corpo(cartao).path("id").asString(), "2500", "2026-12-04", null)
                .statusCode()).isEqualTo(201);
        assertThat(saldo(c.pessoa(), c.nubank())).isEqualByComparingTo("-1500.00");
    }

    @Test
    @DisplayName("MG-69 / TS-011 descrição: padrão, strip e limite de 120 antes do strip")
    void descricaoDosDoisLados() throws Exception {
        var c = cenario();

        for (var ausente : new String[] {null, "", "   "}) {
            var criada = corpo(transferir(c, "1", "2026-12-04", ausente));
            assertThat(criada.path("saida").path("descricao").asString()).isEqualTo("Transferência");
            assertThat(criada.path("entrada").path("descricao").asString()).isEqualTo("Transferência");
        }
        assertThat(corpo(transferir(c, "1", "2026-12-04", "  Reserva  ")).path("entrada").path("descricao").asString())
                .isEqualTo("Reserva");
        assertThat(transferir(c, "1", "2026-12-04", "a".repeat(120)).statusCode()).isEqualTo(201);
        assertThat(api().camposComErro(transferir(c, "1", "2026-12-04", "a".repeat(121)))).containsExactly("descricao");
        assertThat(api().camposComErro(transferir(c, "1", "2026-12-04", "  " + "a".repeat(118) + "  ")))
                .containsExactly("descricao");
    }

    @Test
    @DisplayName("MG-69 / TS-005 transferências ficam fora dos totais de receitas e despesas")
    void foraDosTotais() throws Exception {
        var c = cenario();
        transferir(c, "70", "2026-12-04", null);

        var lista = corpo(api().requisicao("GET", LANCAMENTOS + "?inicio=2026-12-01&fim=2026-12-31", c.pessoa().access(),
                null));

        assertThat(lista.path("content")).hasSize(2);
        assertThat(lista.path("totais").path("receitas").decimalValue()).isEqualByComparingTo("0");
        assertThat(lista.path("totais").path("despesas").decimalValue()).isEqualByComparingTo("0");
    }

    @Test
    @DisplayName("MG-69 / sem token responde 401 no POST e no DELETE; Swagger publica as duas operações")
    void exigeAutenticacaoEPublicaOperacoes() throws Exception {
        var c = cenario();

        assertThat(transferir(new Pessoa(c.pessoa().id(), null), c.nubank(), c.inter(), "1", "2026-12-04", null)
                .statusCode()).isEqualTo(401);
        assertThat(api().requisicao("DELETE", TRANSFERENCIAS + "/" + new ObjectId(), null, null).statusCode())
                .isEqualTo(401);
        var paths = corpo(api().requisicao("GET", "/v3/api-docs", null, null)).path("paths");
        assertThat(paths.path(TRANSFERENCIAS).path("post").path("operationId").asString()).isEqualTo("criarTransferencia");
        assertThat(paths.path(TRANSFERENCIAS + "/{id}").path("delete").path("operationId").asString())
                .isEqualTo("excluirTransferencia");
    }
}
