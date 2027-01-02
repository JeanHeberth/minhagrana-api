package com.br.minhagranaapi.relatorio;

import static org.assertj.core.api.Assertions.assertThat;

import com.br.minhagranaapi.ClienteDaApi;
import com.br.minhagranaapi.ClienteDaApi.Pessoa;
import com.br.minhagranaapi.RelogioDeReferencia;
import com.br.minhagranaapi.TestcontainersConfiguration;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.YearMonth;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** HU-18 (MG-89): relatórios por categoria, evolução mensal e exportação CSV. Cenários do card de teste MG-90. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class RelatorioIT {

    private static final String RAIZ = "/api/v1";
    private static final String RELATORIOS = RAIZ + "/relatorios";

    private final JsonMapper json = new JsonMapper();

    @LocalServerPort
    private int porta;

    private ClienteDaApi api() {
        return new ClienteDaApi(porta);
    }

    private static YearMonth mesAtual() {
        return RelogioDeReferencia.mesAtual();
    }

    private record Massa(Pessoa pessoa, String nubank, String inter, String mercado, String lazer, String salario) {
    }

    private Massa massa() throws Exception {
        var pessoa = api().cadastrarEEntrar();
        return new Massa(pessoa, api().criarConta(pessoa, "Nubank", "0"), api().criarConta(pessoa, "Inter", "0"),
                api().categoriaPadrao(pessoa, "DESPESA", "Mercado"), api().categoriaPadrao(pessoa, "DESPESA", "Lazer"),
                api().categoriaPadrao(pessoa, "RECEITA", "Salário"));
    }

    private void lancar(Massa m, String tipo, String valor, LocalDate data, String descricao, String categoria,
            boolean pago) throws Exception {
        var resposta = api().requisicao("POST", RAIZ + "/lancamentos", m.pessoa().access(), """
                {"tipo":"%s","descricao":"%s","valor":%s,"data":"%s","contaId":"%s","categoriaId":"%s","pago":%s}
                """.formatted(tipo, descricao, valor, data, m.nubank(), categoria, pago));
        assertThat(resposta.statusCode()).as(resposta.body()).isEqualTo(201);
    }

    private HttpResponse<String> get(Pessoa pessoa, String caminho) throws Exception {
        return api().requisicao("GET", RELATORIOS + caminho, pessoa == null ? null : pessoa.access(), null);
    }

    private HttpResponse<byte[]> csv(Pessoa pessoa, String consulta) throws Exception {
        var pedido = HttpRequest.newBuilder(URI.create("http://localhost:" + porta + RELATORIOS + "/lancamentos.csv"
                + consulta)).header("Authorization", "Bearer " + pessoa.access()).GET().build();
        return HttpClient.newHttpClient().send(pedido, HttpResponse.BodyHandlers.ofByteArray());
    }

    private JsonNode corpo(HttpResponse<String> resposta) throws Exception {
        assertThat(resposta.statusCode()).as(resposta.body()).isEqualTo(200);
        return json.readTree(resposta.body());
    }

    @Test
    @DisplayName("MG-89 / HU-18 relatórios exigem autenticação")
    void semTokenResponde401() throws Exception {
        assertThat(get(null, "/categorias").statusCode()).isEqualTo(401);
        assertThat(get(null, "/evolucao").statusCode()).isEqualTo(401);
        assertThat(get(null, "/lancamentos.csv").statusCode()).isEqualTo(401);
    }

    @Test
    @DisplayName("MG-89 / HU-18 categorias soma só pagos, calcula percentual e ignora transferências")
    void categoriasSomaSoPagosComPercentual() throws Exception {
        var m = massa();
        var dia = mesAtual().atDay(10);
        lancar(m, "DESPESA", "200.00", dia, "Feira", m.mercado(), true);
        lancar(m, "DESPESA", "100.00", dia, "Cinema", m.lazer(), true);
        lancar(m, "DESPESA", "999.00", dia, "Pendente", m.lazer(), false);
        lancar(m, "RECEITA", "5000.00", dia, "Salário", m.salario(), true);
        var transferencia = api().requisicao("POST", RAIZ + "/transferencias", m.pessoa().access(), """
                {"contaOrigemId":"%s","contaDestinoId":"%s","valor":50,"data":"%s"}
                """.formatted(m.nubank(), m.inter(), dia));
        assertThat(transferencia.statusCode()).isEqualTo(201);

        var padrao = corpo(get(m.pessoa(), "/categorias"));

        assertThat(padrao.path("tipo").asString()).isEqualTo("DESPESA");
        assertThat(padrao.path("inicio").asString()).isEqualTo(mesAtual().atDay(1).toString());
        assertThat(padrao.path("fim").asString()).isEqualTo(mesAtual().atEndOfMonth().toString());
        assertThat(padrao.path("total").decimalValue()).isEqualByComparingTo("300.00");
        assertThat(padrao.path("itens")).hasSize(2);
        var primeiro = padrao.path("itens").path(0);
        assertThat(primeiro.path("categoria").path("nome").asString()).isEqualTo("Mercado");
        assertThat(primeiro.path("categoria").path("id").asString()).isEqualTo(m.mercado());
        assertThat(primeiro.path("valor").decimalValue()).isEqualByComparingTo("200.00");
        assertThat(primeiro.path("percentual").decimalValue()).isEqualByComparingTo("66.67");
        assertThat(padrao.path("itens").path(1).path("percentual").decimalValue()).isEqualByComparingTo("33.33");

        var receitas = corpo(get(m.pessoa(), "/categorias?tipo=RECEITA"));
        assertThat(receitas.path("total").decimalValue()).isEqualByComparingTo("5000.00");
        assertThat(receitas.path("itens").path(0).path("percentual").decimalValue()).isEqualByComparingTo("100.00");
    }

    @Test
    @DisplayName("MG-89 / HU-18 categorias respeita o período e não mostra dados de outro usuário")
    void categoriasRespeitaPeriodoEDono() throws Exception {
        var m = massa();
        var outro = massa();
        lancar(m, "DESPESA", "10.00", LocalDate.of(2026, 3, 31), "Dentro", m.mercado(), true);
        lancar(m, "DESPESA", "20.00", LocalDate.of(2026, 4, 1), "Fora", m.mercado(), true);
        lancar(outro, "DESPESA", "77.00", LocalDate.of(2026, 3, 15), "Alheio", outro.mercado(), true);

        var relatorio = corpo(get(m.pessoa(), "/categorias?inicio=2026-03-01&fim=2026-03-31"));

        assertThat(relatorio.path("total").decimalValue()).isEqualByComparingTo("10.00");
        assertThat(relatorio.path("itens")).hasSize(1);
        var vazio = corpo(get(m.pessoa(), "/categorias?inicio=2026-01-01&fim=2026-01-31"));
        assertThat(vazio.path("itens")).isEmpty();
        assertThat(vazio.path("total").decimalValue()).isEqualByComparingTo("0.00");
    }

    @Test
    @DisplayName("MG-89 / HU-18 categorias valida período e tipo com 400 e erros[].campo")
    void categoriasValidaParametros() throws Exception {
        var m = massa();

        assertThat(api().camposComErro(get(m.pessoa(), "/categorias?inicio=2026-05-10&fim=2026-05-09")))
                .containsExactly("fim");
        assertThat(api().camposComErro(get(m.pessoa(), "/categorias?tipo=TRANSFERENCIA_SAIDA")))
                .containsExactly("tipo");
        assertThat(api().camposComErro(get(m.pessoa(), "/categorias?tipo=xyz"))).containsExactly("tipo");
        assertThat(api().camposComErro(get(m.pessoa(), "/categorias?inicio=10-05-2026"))).containsExactly("inicio");
        assertThat(api().camposComErro(get(m.pessoa(), "/categorias?inicio=1999-12-31"))).containsExactly("inicio");
        assertThat(api().camposComErro(get(m.pessoa(), "/categorias?fim=2999-01-01"))).containsExactly("fim");
    }

    @Test
    @DisplayName("MG-89 / HU-18 evolução traz 6 meses crescentes até o mês atual, só pagos, com zero nos vazios")
    void evolucaoSeisMeses() throws Exception {
        var m = massa();
        var atual = mesAtual();
        lancar(m, "RECEITA", "8500.00", atual.atDay(5), "Salário", m.salario(), true);
        lancar(m, "DESPESA", "5231.90", atual.atDay(6), "Contas", m.mercado(), true);
        lancar(m, "DESPESA", "999.00", atual.atDay(7), "Pendente", m.mercado(), false);
        lancar(m, "DESPESA", "100.00", atual.minusMonths(2).atDay(3), "Antigo", m.mercado(), true);
        lancar(m, "DESPESA", "55.00", atual.minusMonths(6).atDay(3), "Fora da janela", m.mercado(), true);

        var evolucao = corpo(get(m.pessoa(), "/evolucao")).path("meses");

        assertThat(evolucao).hasSize(6);
        assertThat(evolucao.path(0).path("mes").asString()).isEqualTo(atual.minusMonths(5).toString());
        assertThat(evolucao.path(5).path("mes").asString()).isEqualTo(atual.toString());
        assertThat(evolucao.path(5).path("receitas").decimalValue()).isEqualByComparingTo("8500.00");
        assertThat(evolucao.path(5).path("despesas").decimalValue()).isEqualByComparingTo("5231.90");
        assertThat(evolucao.path(5).path("resultado").decimalValue()).isEqualByComparingTo("3268.10");
        assertThat(evolucao.path(3).path("despesas").decimalValue()).isEqualByComparingTo("100.00");
        assertThat(evolucao.path(3).path("resultado").decimalValue()).isEqualByComparingTo("-100.00");
        assertThat(evolucao.path(0).path("receitas").decimalValue()).isEqualByComparingTo("0.00");
        assertThat(evolucao.path(0).path("despesas").decimalValue()).isEqualByComparingTo("0.00");
        assertThat(corpo(get(m.pessoa(), "/evolucao?meses=12")).path("meses")).hasSize(12);
    }

    @Test
    @DisplayName("MG-89 / HU-18 evolução rejeita meses diferente de 6 ou 12")
    void evolucaoValidaMeses() throws Exception {
        var m = massa();

        for (var invalido : new String[] {"3", "7", "0", "-6", "abc"}) {
            var resposta = get(m.pessoa(), "/evolucao?meses=" + invalido);
            assertThat(resposta.statusCode()).as(invalido).isEqualTo(400);
            assertThat(api().camposComErro(resposta)).as(invalido).containsExactly("meses");
        }
    }

    @Test
    @DisplayName("MG-89 / HU-18 CSV traz pagos e pendentes, sem transferências, no formato do contrato")
    void csvDoPeriodo() throws Exception {
        var m = massa();
        var atual = mesAtual();
        lancar(m, "DESPESA", "452.37", atual.atDay(10), "Mercado do mês", m.mercado(), true);
        lancar(m, "RECEITA", "8500", atual.atDay(5), "Salário; \\\"bônus\\\"", m.salario(), false);
        lancar(m, "DESPESA", "10", atual.atDay(11), "=CMD()", m.lazer(), true);
        var transferencia = api().requisicao("POST", RAIZ + "/transferencias", m.pessoa().access(), """
                {"contaOrigemId":"%s","contaDestinoId":"%s","valor":50,"data":"%s"}
                """.formatted(m.nubank(), m.inter(), atual.atDay(8)));
        assertThat(transferencia.statusCode()).isEqualTo(201);

        var resposta = csv(m.pessoa(), "");

        assertThat(resposta.statusCode()).isEqualTo(200);
        assertThat(resposta.headers().firstValue("Content-Type").orElse("")).isEqualTo("text/csv;charset=UTF-8");
        assertThat(resposta.headers().firstValue("Content-Disposition").orElse(""))
                .isEqualTo("attachment; filename=\"lancamentos-" + atual + ".csv\"");
        var bytes = resposta.body();
        assertThat(bytes).startsWith((byte) 0xEF, (byte) 0xBB, (byte) 0xBF);
        var texto = new String(bytes, 3, bytes.length - 3, StandardCharsets.UTF_8);
        var mes = "/%02d/%d".formatted(atual.getMonthValue(), atual.getYear());
        assertThat(texto).isEqualTo("data;descricao;conta;categoria;tipo;valor;pago\r\n"
                + "05" + mes + ";\"Salário; \"\"bônus\"\"\";Nubank;Salário;RECEITA;8500,00;não\r\n"
                + "10" + mes + ";Mercado do mês;Nubank;Mercado;DESPESA;452,37;sim\r\n"
                + "11" + mes + ";'=CMD();Nubank;Lazer;DESPESA;10,00;sim\r\n");
    }

    @Test
    @DisplayName("MG-89 / HU-18 CSV: nome com período entre meses, período vazio e validações")
    void csvPeriodosENomes() throws Exception {
        var m = massa();

        var cruzando = csv(m.pessoa(), "?inicio=2026-12-20&fim=2027-01-05");
        assertThat(cruzando.statusCode()).isEqualTo(200);
        assertThat(cruzando.headers().firstValue("Content-Disposition").orElse(""))
                .isEqualTo("attachment; filename=\"lancamentos-2026-12-20_2027-01-05.csv\"");
        assertThat(new String(cruzando.body(), 3, cruzando.body().length - 3, StandardCharsets.UTF_8))
                .isEqualTo("data;descricao;conta;categoria;tipo;valor;pago\r\n");

        var longo = csv(m.pessoa(), "?inicio=2000-01-01&fim=" + RelogioDeReferencia.hoje().plusYears(5));
        assertThat(longo.statusCode()).isEqualTo(200);

        var invertido = api().requisicao("GET", RELATORIOS + "/lancamentos.csv?inicio=2026-05-10&fim=2026-05-09",
                m.pessoa().access(), null);
        assertThat(api().camposComErro(invertido)).containsExactly("fim");
        var malformada = api().requisicao("GET", RELATORIOS + "/lancamentos.csv?inicio=ontem", m.pessoa().access(), null);
        assertThat(api().camposComErro(malformada)).containsExactly("inicio");
    }
}
