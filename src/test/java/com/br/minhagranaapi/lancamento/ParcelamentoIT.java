package com.br.minhagranaapi.lancamento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.SoftAssertions.assertSoftly;
import static org.springframework.data.mongodb.core.query.Query.query;

import com.br.minhagranaapi.ClienteDaApi;
import com.br.minhagranaapi.ClienteDaApi.Pessoa;
import com.br.minhagranaapi.RelogioDeReferencia;
import com.br.minhagranaapi.TestcontainersConfiguration;
import java.math.BigDecimal;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** HU-14 Lançamento parcelado (MG-73). Os nomes citam os cenários do card de teste MG-74. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class ParcelamentoIT {

    private static final String LANCAMENTOS = "/api/v1/lancamentos";

    private final JsonMapper json = new JsonMapper();

    @LocalServerPort
    private int porta;

    @Autowired
    private MongoTemplate mongo;

    private ClienteDaApi api() {
        return new ClienteDaApi(porta);
    }

    private record Cenario(Pessoa pessoa, String conta, String despesa, String receita) {
    }

    private Cenario cenario() throws Exception {
        var pessoa = api().cadastrarEEntrar();
        return new Cenario(pessoa, api().criarConta(pessoa, "Nubank", "1000"),
                api().categoriaPadrao(pessoa, "DESPESA", "Compras"), api().categoriaPadrao(pessoa, "RECEITA", "Salário"));
    }

    private HttpResponse<String> parcelar(Cenario c, String descricao, String valor, String data, int parcelas,
            String extras) throws Exception {
        return lancar(c, descricao, valor, data, ",\"parcelas\":" + parcelas + extras);
    }

    private HttpResponse<String> lancar(Cenario c, String descricao, String valor, String data, String extras)
            throws Exception {
        return api().requisicao("POST", LANCAMENTOS, c.pessoa().access(), """
                {"tipo":"DESPESA","descricao":"%s","valor":%s,"data":"%s","contaId":"%s","categoriaId":"%s"%s}
                """.formatted(descricao, valor, data, c.conta(), c.despesa(), extras));
    }

    private List<JsonNode> parcelas(Cenario c) throws Exception {
        var resposta = api().requisicao("GET", LANCAMENTOS + "?inicio=2026-01-01&fim=2031-12-31&size=100&sort=data,asc",
                c.pessoa().access(), null);
        assertThat(resposta.statusCode()).isEqualTo(200);
        var itens = new ArrayList<JsonNode>();
        json.readTree(resposta.body()).path("content").forEach(itens::add);
        return itens;
    }

    private long total(Cenario c) {
        return mongo.count(query(Criteria.where("usuarioId").is(c.pessoa().id())), "lancamentos");
    }

    private BigDecimal saldo(Cenario c) throws Exception {
        var resposta = api().requisicao("GET", "/api/v1/contas/" + c.conta(), c.pessoa().access(), null);
        return json.readTree(resposta.body()).path("saldoAtual").decimalValue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"2.5", "\"2\"", "null"})
    @DisplayName("MG-104 / TS-013 parcelas de tipo inválido respondem 400 sem gravar lançamentos")
    void parcelasDeTipoInvalidoSaoRejeitadas(String valorJson) throws Exception {
        var c = cenario();
        var resposta = lancar(c, "Compra", "100", "2026-12-10", ",\"parcelas\":" + valorJson);

        assertSoftly(verificacao -> {
            verificacao.assertThat(resposta.statusCode()).isEqualTo(400);
            verificacao.assertThat(resposta.headers().firstValue("Content-Type").orElse(""))
                    .startsWith("application/problem+json");
            verificacao.assertThat(json.readTree(resposta.body()).path("erros").findValuesAsString("campo"))
                    .containsExactly("parcelas");
            verificacao.assertThat(total(c)).isZero();
        });
    }

    @Test
    @DisplayName("MG-104 / TS-013 omitir parcelas cria um lançamento avulso")
    void parcelasOmitidasCriamLancamentoAvulso() throws Exception {
        var c = cenario();
        var resposta = lancar(c, "Compra", "100", "2026-12-10", "");

        assertThat(resposta.statusCode()).isEqualTo(201);
        assertThat(json.readTree(resposta.body()).hasNonNull("parcelamento")).isFalse();
        assertThat(total(c)).isEqualTo(1);
    }

    @Test
    @DisplayName("MG-73 / TS-001 três parcelas de 100,00 dão 33,33 + 33,33 + 33,34, em meses seguidos, e devolve a primeira")
    void divideOValorEDevolveAPrimeira() throws Exception {
        var c = cenario();

        var resposta = parcelar(c, "Compra", "100", "2026-12-10", 3, "");

        assertThat(resposta.statusCode()).isEqualTo(201);
        var primeira = json.readTree(resposta.body());
        assertThat(primeira.path("descricao").asString()).isEqualTo("Compra (1/3)");
        assertThat(primeira.path("parcelamento").path("numero").asInt()).isEqualTo(1);
        assertThat(primeira.path("parcelamento").path("total").asInt()).isEqualTo(3);
        var todas = parcelas(c);
        assertThat(todas).extracting(p -> p.path("valor").decimalValue())
                .containsExactly(new BigDecimal("33.33"), new BigDecimal("33.33"), new BigDecimal("33.34"));
        assertThat(todas).extracting(p -> p.path("descricao").asString())
                .containsExactly("Compra (1/3)", "Compra (2/3)", "Compra (3/3)");
        assertThat(todas).extracting(p -> p.path("data").asString())
                .containsExactly("2026-12-10", "2027-01-10", "2027-02-10");
        assertThat(todas).extracting(p -> p.path("parcelamento").path("id").asString()).containsOnly(
                primeira.path("parcelamento").path("id").asString());
        var gravado = mongo.getCollection("lancamentos").find(new org.bson.Document("parcelamento.id",
                new ObjectId(primeira.path("parcelamento").path("id").asString()))).into(new ArrayList<>());
        assertThat(gravado).hasSize(3);
    }

    @Test
    @DisplayName("MG-73 / TS-002 e TS-012 parcelas 1 e 49 respondem 400; 2 e 48 respondem 201 (sem o 422 da P3)")
    void limitesDeParcelas() throws Exception {
        var c = cenario();

        assertThat(parcelar(c, "TV", "1200", "2026-12-10", 1, "").statusCode()).isEqualTo(400);
        assertThat(parcelar(c, "TV", "1200", "2026-12-10", 49, "").statusCode()).isEqualTo(400);
        assertThat(total(c)).isZero();
        assertThat(parcelar(c, "TV", "1200", "2026-12-10", 2, "").statusCode()).isEqualTo(201);
        assertThat(parcelar(c, "TV", "1200", "2026-12-10", 48, "").statusCode()).isEqualTo(201);
        assertThat(total(c)).isEqualTo(50);
    }

    @Test
    @DisplayName("MG-73 / TS-005 datas a partir da data original com último dia do mês; RN14 em todas as parcelas")
    void datasDasParcelas() throws Exception {
        var c = cenario();

        assertThat(parcelar(c, "Compra", "100", "2027-01-31", 4, "").statusCode()).isEqualTo(201);
        assertThat(parcelas(c)).extracting(p -> p.path("data").asString())
                .containsExactly("2027-01-31", "2027-02-28", "2027-03-31", "2027-04-30");

        // A primeira parcela cai no limite da RN14 (hoje + 5 anos) e as seguintes já passam dele.
        var limite = RelogioDeReferencia.hoje().plusYears(5).toString();
        var fora = parcelar(c, "Compra", "100", limite, 3, "");
        assertThat(fora.statusCode()).isEqualTo(400);
        assertThat(api().camposComErro(fora)).contains("data");
        assertThat(parcelar(c, "Compra", "100", "1999-12-31", 3, "").statusCode()).isEqualTo(400);
        assertThat(total(c)).isEqualTo(4);
    }

    @Test
    @DisplayName("MG-73 / TS-006 valor total menor que N centavos responde 400 no campo valor; 0,10 em 10 dá 0,01 cada")
    void valorMinimoPorParcela() throws Exception {
        var c = cenario();

        var recusada = parcelar(c, "Bala", "0.05", "2026-12-10", 10, "");
        assertThat(recusada.statusCode()).isEqualTo(400);
        assertThat(api().camposComErro(recusada)).contains("valor");
        assertThat(total(c)).isZero();
        assertThat(parcelar(c, "Bala", "0.10", "2026-12-10", 10, "").statusCode()).isEqualTo(201);
        assertThat(parcelas(c)).hasSize(10).extracting(p -> p.path("valor").decimalValue())
                .containsOnly(new BigDecimal("0.01"));
    }

    @Test
    @DisplayName("MG-73 / TS-007 só a primeira parcela segue o pago e altera o saldo; observação em todas")
    void pagoSoNaPrimeira() throws Exception {
        var c = cenario();

        assertThat(parcelar(c, "TV", "300", "2026-12-10", 3, ",\"observacao\":\"x\"").statusCode()).isEqualTo(201);

        assertThat(parcelas(c)).extracting(p -> p.path("pago").asBoolean()).containsExactly(true, false, false);
        assertThat(parcelas(c)).extracting(p -> p.path("observacao").asString()).containsOnly("x");
        assertThat(saldo(c)).isEqualByComparingTo("900.00");

        var pendente = cenario();
        assertThat(parcelar(pendente, "TV", "300", "2026-12-10", 3, ",\"pago\":false").statusCode()).isEqualTo(201);
        assertThat(parcelas(pendente)).extracting(p -> p.path("pago").asBoolean()).containsOnly(false);
        assertThat(saldo(pendente)).isEqualByComparingTo("1000.00");
    }

    @Test
    @DisplayName("MG-73 / TS-008 descrição final de até 120 caracteres com o sufixo; acima disso 400 no campo descricao")
    void limiteDaDescricao() throws Exception {
        var c = cenario();

        var recusada = parcelar(c, "a".repeat(115), "100", "2026-12-10", 3, "");
        assertThat(recusada.statusCode()).isEqualTo(400);
        assertThat(api().camposComErro(recusada)).contains("descricao");
        assertThat(total(c)).isZero();
        assertThat(parcelar(c, "a".repeat(114), "100", "2026-12-10", 3, "").statusCode()).isEqualTo(201);
        assertThat(parcelas(c)).extracting(p -> p.path("descricao").asString().length()).containsOnly(120);
    }

    @Test
    @DisplayName("MG-73 / TS-009 receita também pode ser parcelada")
    void receitaParcelada() throws Exception {
        var c = cenario();

        var resposta = api().requisicao("POST", LANCAMENTOS, c.pessoa().access(), """
                {"tipo":"RECEITA","descricao":"Venda","valor":90,"data":"2026-12-10","contaId":"%s","categoriaId":"%s","parcelas":3}
                """.formatted(c.conta(), c.receita()));

        assertThat(resposta.statusCode()).isEqualTo(201);
        assertThat(parcelas(c)).extracting(p -> p.path("tipo").asString()).containsOnly("RECEITA").hasSize(3);
    }

    private String idDaParcela(Cenario c, int numero) throws Exception {
        return idDaParcela(c, "", numero);
    }

    private String idDaParcela(Cenario c, String prefixo, int numero) throws Exception {
        return parcelas(c).stream().filter(p -> p.path("descricao").asString().startsWith(prefixo))
                .filter(p -> p.path("parcelamento").path("numero").asInt() == numero)
                .findFirst().orElseThrow().path("id").asString();
    }

    private int excluir(Cenario c, String id, String escopo) throws Exception {
        return api().requisicao("DELETE", LANCAMENTOS + "/" + id + escopo, c.pessoa().access(), null).statusCode();
    }

    private List<Integer> numeros(Cenario c) throws Exception {
        return parcelas(c).stream().map(p -> p.path("parcelamento").path("numero").asInt()).toList();
    }

    @Test
    @DisplayName("MG-73 / TS-003 e TS-010 exclusão por escopo ESTA, FUTURAS e TODAS, com saldos recalculados")
    void exclusaoPorEscopo() throws Exception {
        var c = cenario();
        assertThat(parcelar(c, "Compra", "500", "2026-12-10", 5, ",\"pago\":true").statusCode()).isEqualTo(201);

        assertThat(excluir(c, idDaParcela(c, 3), "?escopo=FUTURAS")).isEqualTo(204);
        assertThat(numeros(c)).containsExactly(1, 2);
        assertThat(excluir(c, idDaParcela(c, 2), "")).isEqualTo(204);
        assertThat(numeros(c)).containsExactly(1);
        assertThat(saldo(c)).isEqualByComparingTo("900.00");

        assertThat(parcelar(c, "Outra", "300", "2026-12-10", 3, "").statusCode()).isEqualTo(201);
        assertThat(excluir(c, idDaParcela(c, "Outra", 1), "?escopo=ESTA")).isEqualTo(204);
        var restante = parcelas(c).stream().filter(p -> p.path("descricao").asString().startsWith("Outra")).toList();
        assertThat(restante).hasSize(2);
        assertThat(excluir(c, restante.get(0).path("id").asString(), "?escopo=TODAS")).isEqualTo(204);
        assertThat(parcelas(c).stream().filter(p -> p.path("descricao").asString().startsWith("Outra"))).isEmpty();
        assertThat(numeros(c)).containsExactly(1);
        assertThat(saldo(c)).isEqualByComparingTo("900.00");
    }

    @Test
    @DisplayName("MG-73 / TS-004 parcela de outro usuário responde 404 e nada é excluído")
    void parcelaDeOutroUsuario() throws Exception {
        var dona = cenario();
        assertThat(parcelar(dona, "Compra", "100", "2026-12-10", 3, "").statusCode()).isEqualTo(201);
        var intrusa = api().cadastrarEEntrar();

        var resposta = api().requisicao("DELETE", LANCAMENTOS + "/" + idDaParcela(dona, 1) + "?escopo=TODAS",
                intrusa.access(), null);

        assertThat(resposta.statusCode()).isEqualTo(404);
        assertThat(total(dona)).isEqualTo(3);
        assertThat(api().requisicao("POST", LANCAMENTOS, null, "{}").statusCode()).isEqualTo(401);
    }

    @Test
    @DisplayName("MG-73 / TS-011 editar ou pagar a parcela 2 muda só ela e mantém o parcelamento")
    void edicaoEPagamentoValemSoParaAParcela() throws Exception {
        var c = cenario();
        assertThat(parcelar(c, "TV", "300", "2026-12-10", 3, "").statusCode()).isEqualTo(201);
        var segunda = idDaParcela(c, 2);
        var grupo = parcelas(c).get(1).path("parcelamento").path("id").asString();

        var edicao = api().requisicao("PUT", LANCAMENTOS + "/" + segunda, c.pessoa().access(), """
                {"descricao":"TV nova","valor":120,"data":"2027-01-12","contaId":"%s","categoriaId":"%s"}
                """.formatted(c.conta(), c.despesa()));
        var pagamento = api().requisicao("PATCH", LANCAMENTOS + "/" + segunda + "/pagar", c.pessoa().access(), null);

        assertThat(edicao.statusCode()).isEqualTo(200);
        assertThat(pagamento.statusCode()).isEqualTo(200);
        var todas = parcelas(c);
        assertThat(todas).extracting(p -> p.path("descricao").asString())
                .containsExactly("TV (1/3)", "TV nova", "TV (3/3)");
        assertThat(todas).extracting(p -> p.path("valor").decimalValue().setScale(2))
                .containsExactly(new BigDecimal("100.00"), new BigDecimal("120.00"), new BigDecimal("100.00"));
        assertThat(todas).extracting(p -> p.path("pago").asBoolean()).containsExactly(true, true, false);
        assertThat(todas).extracting(p -> p.path("parcelamento").path("id").asString()).containsOnly(grupo);
        assertThat(todas).extracting(p -> p.path("parcelamento").path("total").asInt()).containsOnly(3);
    }
}
