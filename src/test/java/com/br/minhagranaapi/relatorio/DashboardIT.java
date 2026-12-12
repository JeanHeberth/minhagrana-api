package com.br.minhagranaapi.relatorio;

import static org.assertj.core.api.Assertions.assertThat;

import com.br.minhagranaapi.ClienteDaApi;
import com.br.minhagranaapi.ClienteDaApi.Pessoa;
import com.br.minhagranaapi.TestcontainersConfiguration;
import com.br.minhagranaapi.lancamento.domain.Lancamento;
import com.br.minhagranaapi.lancamento.domain.TipoLancamento;
import java.math.BigDecimal;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.data.mongodb.core.MongoTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** HU-17 (MG-85): GET /dashboard. Cenários do card de teste MG-86, com as decisões D1 a D7 do PO. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class DashboardIT {

    private static final String RAIZ = "/api/v1";
    private static final String DASHBOARD = RAIZ + "/dashboard";

    private final JsonMapper json = new JsonMapper();

    @LocalServerPort
    private int porta;

    @Autowired
    private MongoTemplate mongo;

    private ClienteDaApi api() {
        return new ClienteDaApi(porta);
    }

    private static YearMonth mesAtual() {
        return YearMonth.now(ZoneId.of("America/Sao_Paulo"));
    }

    private record Massa(Pessoa pessoa, String nubank, String inter, String mercado, String lazer, String salario) {
    }

    private Massa massa() throws Exception {
        var pessoa = api().cadastrarEEntrar();
        return new Massa(pessoa, api().criarConta(pessoa, "Nubank", "1000"), api().criarConta(pessoa, "Inter", "0"),
                api().categoriaPadrao(pessoa, "DESPESA", "Mercado"), api().categoriaPadrao(pessoa, "DESPESA", "Lazer"),
                api().categoriaPadrao(pessoa, "RECEITA", "Salário"));
    }

    private String lancar(Massa m, String tipo, String valor, LocalDate data, String descricao, String categoria,
            boolean pago) throws Exception {
        var resposta = api().requisicao("POST", RAIZ + "/lancamentos", m.pessoa().access(), """
                {"tipo":"%s","descricao":"%s","valor":%s,"data":"%s","contaId":"%s","categoriaId":"%s","pago":%s}
                """.formatted(tipo, descricao, valor, data, m.nubank(), categoria, pago));
        assertThat(resposta.statusCode()).as(resposta.body()).isEqualTo(201);
        return json.readTree(resposta.body()).path("id").asString();
    }

    private void transferir(Massa m, String valor, LocalDate data) throws Exception {
        var resposta = api().requisicao("POST", RAIZ + "/transferencias", m.pessoa().access(), """
                {"contaOrigemId":"%s","contaDestinoId":"%s","valor":%s,"data":"%s"}
                """.formatted(m.nubank(), m.inter(), valor, data));
        assertThat(resposta.statusCode()).as(resposta.body()).isEqualTo(201);
    }

    private void orcar(Massa m, String categoria, YearMonth mes, String limite) throws Exception {
        var resposta = api().requisicao("POST", RAIZ + "/orcamentos", m.pessoa().access(), """
                {"categoriaId":"%s","mes":"%s","valorLimite":%s}
                """.formatted(categoria, mes, limite));
        assertThat(resposta.statusCode()).as(resposta.body()).isEqualTo(201);
    }

    private HttpResponse<String> get(Pessoa pessoa, String consulta) throws Exception {
        return api().requisicao("GET", DASHBOARD + consulta, pessoa == null ? null : pessoa.access(), null);
    }

    private JsonNode corpo(HttpResponse<String> resposta) throws Exception {
        assertThat(resposta.statusCode()).as(resposta.body()).isEqualTo(200);
        return json.readTree(resposta.body());
    }

    @Test
    @DisplayName("MG-85 / HU-17 dashboard exige autenticação")
    void semTokenResponde401() throws Exception {
        assertThat(get(null, "").statusCode()).isEqualTo(401);
    }

    @Test
    @DisplayName("MG-85 / HU-17 totais do mês somam só pagos, sem transferências; mês padrão é o atual")
    void totaisDoMes() throws Exception {
        var m = massa();
        var dia = mesAtual().atDay(10);
        lancar(m, "RECEITA", "8500.00", dia, "Salário", m.salario(), true);
        lancar(m, "DESPESA", "5231.90", dia, "Contas", m.mercado(), true);
        lancar(m, "DESPESA", "999.00", dia, "Pendente", m.mercado(), false);
        lancar(m, "DESPESA", "77.00", mesAtual().minusMonths(1).atDay(10), "Mês passado", m.mercado(), true);
        transferir(m, "50", dia);

        var dashboard = corpo(get(m.pessoa(), ""));

        assertThat(dashboard.path("mes").asString()).isEqualTo(mesAtual().toString());
        assertThat(dashboard.path("receitas").decimalValue()).isEqualByComparingTo("8500.00");
        assertThat(dashboard.path("despesas").decimalValue()).isEqualByComparingTo("5231.90");
        assertThat(dashboard.path("resultado").decimalValue()).isEqualByComparingTo("3268.10");
        assertThat(corpo(get(m.pessoa(), "?mes=" + mesAtual())).path("despesas").decimalValue())
                .isEqualByComparingTo("5231.90");
    }

    @Test
    @DisplayName("MG-85 / HU-17 saldoTotal é o saldo atual das contas não arquivadas, inclui transferências e não "
            + "depende do mês")
    void saldoTotal() throws Exception {
        var m = massa();
        var dia = mesAtual().atDay(10);
        lancar(m, "RECEITA", "500.00", dia, "Salário", m.salario(), true);
        lancar(m, "DESPESA", "300.00", dia, "Pendente", m.mercado(), false);
        transferir(m, "50", dia);
        var arquivada = api().criarConta(m.pessoa(), "Velha", "10000");
        assertThat(api().requisicao("PATCH", RAIZ + "/contas/" + arquivada + "/arquivar", m.pessoa().access(), null)
                .statusCode()).isEqualTo(204);

        // Nubank 1000 + 500 - 50 (saída) e Inter 0 + 50 (entrada); a conta arquivada fica de fora.
        assertThat(corpo(get(m.pessoa(), "")).path("saldoTotal").decimalValue()).isEqualByComparingTo("1500.00");
        assertThat(corpo(get(m.pessoa(), "?mes=2020-01")).path("saldoTotal").decimalValue())
                .isEqualByComparingTo("1500.00");
    }

    @Test
    @DisplayName("MG-85 / HU-17 mês sem movimento responde 200 com zeros e listas vazias")
    void mesSemMovimento() throws Exception {
        var m = massa();

        var dashboard = corpo(get(m.pessoa(), "?mes=2020-01"));

        assertThat(dashboard.path("mes").asString()).isEqualTo("2020-01");
        assertThat(dashboard.path("receitas").decimalValue()).isEqualByComparingTo("0.00");
        assertThat(dashboard.path("despesas").decimalValue()).isEqualByComparingTo("0.00");
        assertThat(dashboard.path("resultado").decimalValue()).isEqualByComparingTo("0.00");
        assertThat(dashboard.path("saldoTotal").decimalValue()).isEqualByComparingTo("1000.00");
        assertThat(dashboard.path("despesasPorCategoria").isArray()).isTrue();
        assertThat(dashboard.path("despesasPorCategoria")).isEmpty();
        assertThat(dashboard.path("ultimosLancamentos").isArray()).isTrue();
        assertThat(dashboard.path("ultimosLancamentos")).isEmpty();
        assertThat(dashboard.path("alertas").isArray()).isTrue();
        assertThat(dashboard.path("alertas")).isEmpty();
    }

    @Test
    @DisplayName("MG-85 / HU-17 despesas por categoria: só pagas, valor decrescente, percentual com 2 casas")
    void despesasPorCategoria() throws Exception {
        var m = massa();
        var dia = mesAtual().atDay(10);
        lancar(m, "DESPESA", "200.00", dia, "Feira", m.mercado(), true);
        lancar(m, "DESPESA", "100.00", dia, "Cinema", m.lazer(), true);
        lancar(m, "DESPESA", "999.00", dia, "Pendente", m.lazer(), false);
        lancar(m, "RECEITA", "5000.00", dia, "Salário", m.salario(), true);

        var itens = corpo(get(m.pessoa(), "")).path("despesasPorCategoria");

        assertThat(itens).hasSize(2);
        assertThat(itens.path(0).path("categoria").path("nome").asString()).isEqualTo("Mercado");
        assertThat(itens.path(0).path("categoria").path("id").asString()).isEqualTo(m.mercado());
        assertThat(itens.path(0).path("valor").decimalValue()).isEqualByComparingTo("200.00");
        assertThat(itens.path(0).path("percentual").decimalValue()).isEqualByComparingTo("66.67");
        assertThat(itens.path(1).path("categoria").path("nome").asString()).isEqualTo("Lazer");
        assertThat(itens.path(1).path("percentual").decimalValue()).isEqualByComparingTo("33.33");
    }

    @Test
    @DisplayName("MG-85 / HU-17 últimos lançamentos: 5 do mês, pagos e pendentes, sem transferências, data e id "
            + "decrescentes")
    void ultimosLancamentos() throws Exception {
        var m = massa();
        var mes = mesAtual();
        var ids = new ArrayList<String>();
        ids.add(lancar(m, "DESPESA", "1.00", mes.atDay(1), "Mais antigo", m.mercado(), true));
        ids.add(lancar(m, "DESPESA", "2.00", mes.atDay(2), "Pendente", m.mercado(), false));
        var mesmoDiaA = lancar(m, "DESPESA", "3.00", mes.atDay(3), "Empate A", m.mercado(), true);
        var mesmoDiaB = lancar(m, "RECEITA", "4.00", mes.atDay(3), "Empate B", m.salario(), true);
        ids.add(lancar(m, "DESPESA", "5.00", mes.atDay(4), "Quarto dia", m.mercado(), true));
        ids.add(lancar(m, "DESPESA", "6.00", mes.atDay(5), "Quinto dia", m.mercado(), false));
        lancar(m, "DESPESA", "7.00", mes.minusMonths(1).atDay(5), "Outro mês", m.mercado(), true);
        transferir(m, "50", mes.atEndOfMonth());

        var ultimos = corpo(get(m.pessoa(), "")).path("ultimosLancamentos");

        assertThat(ultimos).hasSize(5);
        assertThat(ultimos.path(0).path("descricao").asString()).isEqualTo("Quinto dia");
        assertThat(ultimos.path(0).path("pago").asBoolean()).isFalse();
        assertThat(ultimos.path(1).path("descricao").asString()).isEqualTo("Quarto dia");
        // Mesmo dia: o id maior vem primeiro (Empate B foi criado depois de Empate A).
        assertThat(ultimos.path(2).path("id").asString()).isEqualTo(mesmoDiaB);
        assertThat(ultimos.path(3).path("id").asString()).isEqualTo(mesmoDiaA);
        assertThat(ultimos.path(4).path("descricao").asString()).isEqualTo("Pendente");
        assertThat(ultimos.path(0).path("conta").path("nome").asString()).isEqualTo("Nubank");
        assertThat(ultimos.path(0).path("categoria").path("nome").asString()).isEqualTo("Mercado");
        ultimos.forEach(item -> assertThat(item.path("tipo").asString()).isIn("RECEITA", "DESPESA"));
    }

    @Test
    @DisplayName("MG-85 / HU-17 alertas: orçamentos do mês em ATENCAO ou ESTOURADO, com pendentes, por percentual")
    void alertas() throws Exception {
        var m = massa();
        var mes = mesAtual();
        var dia = mes.atDay(10);
        orcar(m, m.mercado(), mes, "100.00");
        orcar(m, m.lazer(), mes, "100.00");
        var saude = api().categoriaPadrao(m.pessoa(), "DESPESA", "Saúde");
        orcar(m, saude, mes, "100.00");
        lancar(m, "DESPESA", "80.00", dia, "Mercado atenção", m.mercado(), true);
        lancar(m, "DESPESA", "50.00", dia, "Lazer pendente", m.lazer(), false);
        lancar(m, "DESPESA", "70.00", dia, "Lazer pago", m.lazer(), true);
        lancar(m, "DESPESA", "10.00", dia, "Saúde ok", saude, true);

        var alertas = corpo(get(m.pessoa(), "")).path("alertas");

        assertThat(alertas).hasSize(2);
        assertThat(alertas.path(0).path("categoria").path("nome").asString()).isEqualTo("Lazer");
        assertThat(alertas.path(0).path("status").asString()).isEqualTo("ESTOURADO");
        assertThat(alertas.path(0).path("gasto").decimalValue()).isEqualByComparingTo("120.00");
        assertThat(alertas.path(0).path("percentual").decimalValue()).isEqualByComparingTo("120.00");
        assertThat(alertas.path(0).path("valorLimite").decimalValue()).isEqualByComparingTo("100.00");
        assertThat(alertas.path(0).path("mes").asString()).isEqualTo(mes.toString());
        assertThat(alertas.path(1).path("categoria").path("nome").asString()).isEqualTo("Mercado");
        assertThat(alertas.path(1).path("status").asString()).isEqualTo("ATENCAO");
    }

    @Test
    @DisplayName("MG-85 / HU-17 mês inválido responde 400 com erros[].campo = mes")
    void mesInvalido() throws Exception {
        var m = massa();

        for (var invalido : new String[] {"2027-13", "2027-00", "202701", "abc", "2027-1", ""}) {
            var resposta = get(m.pessoa(), "?mes=" + invalido);
            assertThat(resposta.statusCode()).as(invalido).isEqualTo(400);
            assertThat(api().camposComErro(resposta)).as(invalido).containsExactly("mes");
        }
    }

    @Test
    @DisplayName("MG-85 / HU-17 dashboard não mostra dados de outro usuário (RN05)")
    void isolamentoPorUsuario() throws Exception {
        var m = massa();
        var outro = massa();
        var dia = mesAtual().atDay(10);
        lancar(outro, "DESPESA", "77.00", dia, "Alheio", outro.mercado(), true);
        orcar(outro, outro.mercado(), mesAtual(), "10.00");

        var dashboard = corpo(get(m.pessoa(), ""));

        assertThat(dashboard.path("despesas").decimalValue()).isEqualByComparingTo("0.00");
        assertThat(dashboard.path("saldoTotal").decimalValue()).isEqualByComparingTo("1000.00");
        assertThat(dashboard.path("despesasPorCategoria")).isEmpty();
        assertThat(dashboard.path("ultimosLancamentos")).isEmpty();
        assertThat(dashboard.path("alertas")).isEmpty();
    }

    /**
     * RNF04: p95 ≤ 300 ms com 10 mil lançamentos. Massa gravada direto no MongoDB (Testcontainers), 10 mil
     * lançamentos do usuário espalhados em 12 meses, e 40 chamadas medidas depois de 5 de aquecimento. O índice
     * { usuarioId, data } vem da migração V001.
     */
    @Test
    @DisplayName("MG-85 / RNF04 dashboard com 10 mil lançamentos responde com p95 de até 300 ms")
    void desempenhoComDezMilLancamentos() throws Exception {
        var m = massa();
        var agora = Instant.now();
        var mes = mesAtual();
        var lote = new ArrayList<Lancamento>();
        for (int i = 0; i < 10_000; i++) {
            var lancamento = new Lancamento();
            lancamento.setUsuarioId(m.pessoa().id().toHexString());
            lancamento.setContaId(m.nubank());
            lancamento.setCategoriaId(i % 2 == 0 ? m.mercado() : m.lazer());
            lancamento.setTipo(i % 5 == 0 ? TipoLancamento.RECEITA : TipoLancamento.DESPESA);
            lancamento.setDescricao("Massa " + i);
            lancamento.setValor(BigDecimal.valueOf(1 + i % 97, 2));
            lancamento.setData(mes.minusMonths(i % 12).atDay(1 + i % 28).toString());
            lancamento.setPago(i % 3 != 0);
            lancamento.setCriadoEm(agora);
            lancamento.setAtualizadoEm(agora);
            lote.add(lancamento);
        }
        mongo.insertAll(lote);
        orcar(m, m.mercado(), mes, "100.00");
        assertThat(mongo.indexOps("lancamentos").getIndexInfo()).anySatisfy(indice -> assertThat(
                indice.getIndexFields().stream().map(campo -> campo.getKey()).toList())
                .containsExactly("usuarioId", "data"));

        for (int i = 0; i < 5; i++) {
            assertThat(get(m.pessoa(), "").statusCode()).isEqualTo(200);
        }
        var duracoes = new ArrayList<Long>();
        for (int i = 0; i < 40; i++) {
            var inicio = System.nanoTime();
            var resposta = get(m.pessoa(), "");
            duracoes.add((System.nanoTime() - inicio) / 1_000_000);
            assertThat(resposta.statusCode()).isEqualTo(200);
        }
        Collections.sort(duracoes);
        var p95 = duracoes.get((int) Math.ceil(0.95 * duracoes.size()) - 1);
        System.out.println("RNF04 dashboard com 10000 lançamentos: p95=" + p95 + " ms, mediana="
                + duracoes.get(duracoes.size() / 2) + " ms, máximo=" + duracoes.get(duracoes.size() - 1) + " ms");
        assertThat(p95).as("p95 em ms, medidas: %s", duracoes).isLessThanOrEqualTo(300L);
        assertThat(List.copyOf(duracoes)).hasSize(40);
    }
}
