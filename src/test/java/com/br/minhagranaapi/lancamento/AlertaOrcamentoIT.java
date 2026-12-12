package com.br.minhagranaapi.lancamento;

import static org.assertj.core.api.Assertions.assertThat;

import com.br.minhagranaapi.ClienteDaApi;
import com.br.minhagranaapi.ClienteDaApi.Pessoa;
import com.br.minhagranaapi.TestcontainersConfiguration;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** HU-16 Alertas de orçamento (MG-81). Os nomes citam os cenários do card de teste MG-82. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class AlertaOrcamentoIT {

    private static final String LANCAMENTOS = "/api/v1/lancamentos";
    private static final String CONTAS = "/api/v1/contas";
    private static final String CATEGORIAS = "/api/v1/categorias";
    private static final String ORCAMENTOS = "/api/v1/orcamentos";
    private static final String MES = "2026-12";

    private final JsonMapper json = new JsonMapper();

    @LocalServerPort
    private int porta;

    private record Cenario(Pessoa pessoa, String conta, String mercado) {
    }

    private Cenario cenario(String limite) throws Exception {
        var pessoa = new ClienteDaApi(porta).cadastrarEEntrar();
        var conta = id(requisicao("POST", CONTAS, pessoa, """
                {"nome":"Nubank","tipo":"CORRENTE","saldoInicial":1000.00}"""));
        var mercado = categoria(pessoa, "DESPESA", "Mercado");
        if (limite != null) {
            var criado = requisicao("POST", ORCAMENTOS, pessoa, """
                    {"categoriaId":"%s","mes":"%s","valorLimite":%s}""".formatted(mercado, MES, limite));
            assertThat(criado.statusCode()).isEqualTo(201);
        }
        return new Cenario(pessoa, conta, mercado);
    }

    @Test
    @DisplayName("MG-81 / TS-001 gasto de 79,99% fica OK e a resposta não traz alertaOrcamento")
    void abaixoDeOitentaPorCentoNaoAlerta() throws Exception {
        var c = cenario("100.00");

        var resposta = despesa(c, "79.99", "2026-12-05", true);

        assertThat(resposta.statusCode()).isEqualTo(201);
        assertThat(json.readTree(resposta.body()).has("alertaOrcamento")).isFalse();
    }

    @Test
    @DisplayName("MG-81 / TS-002 e TS-006 lançamento que leva a exatos 80% devolve ATENCAO")
    void oitentaPorCentoAlertaAtencao() throws Exception {
        var c = cenario("100.00");

        var alerta = json.readTree(despesa(c, "80.00", "2026-12-05", true).body()).path("alertaOrcamento");

        assertThat(alerta.path("categoria").asString()).isEqualTo("Mercado");
        assertThat(alerta.path("percentual").decimalValue()).isEqualByComparingTo("80.00");
        assertThat(alerta.path("status").asString()).isEqualTo("ATENCAO");
    }

    @Test
    @DisplayName("MG-81 / TS-003 99,99% ainda é ATENCAO e 100% é ESTOURADO (TS-004)")
    void limitesDeNoventaENoveEDeCemPorCento() throws Exception {
        var c = cenario("100.00");

        var atencao = json.readTree(despesa(c, "99.99", "2026-12-05", true).body()).path("alertaOrcamento");
        var estouro = json.readTree(despesa(c, "0.01", "2026-12-06", true).body()).path("alertaOrcamento");

        assertThat(atencao.path("status").asString()).isEqualTo("ATENCAO");
        assertThat(atencao.path("percentual").decimalValue()).isEqualByComparingTo("99.99");
        assertThat(estouro.path("status").asString()).isEqualTo("ESTOURADO");
        assertThat(estouro.path("percentual").decimalValue()).isEqualByComparingTo("100.00");
    }

    @Test
    @DisplayName("MG-81 / TS-005 lançamento pendente entra no cálculo")
    void pendenteEntraNoCalculo() throws Exception {
        var c = cenario("100.00");

        var alerta = json.readTree(despesa(c, "85.00", "2026-12-05", false).body()).path("alertaOrcamento");

        assertThat(alerta.path("status").asString()).isEqualTo("ATENCAO");
    }

    @Test
    @DisplayName("MG-81 status inalterado, sem orçamento, outro mês e receita não geram alerta")
    void semMudancaDeStatusNaoAlerta() throws Exception {
        var c = cenario("100.00");
        despesa(c, "85.00", "2026-12-05", true);

        var mesmoStatus = json.readTree(despesa(c, "5.00", "2026-12-06", true).body());
        var outroMes = json.readTree(despesa(c, "500.00", "2027-01-06", true).body());
        var receita = categoria(c.pessoa(), "RECEITA", "Salário");
        var salario = json.readTree(requisicao("POST", LANCAMENTOS, c.pessoa(), """
                {"tipo":"RECEITA","descricao":"Salário","valor":5000.00,"data":"2026-12-06","contaId":"%s",
                 "categoriaId":"%s"}""".formatted(c.conta(), receita)).body());

        assertThat(mesmoStatus.has("alertaOrcamento")).isFalse();
        assertThat(outroMes.has("alertaOrcamento")).isFalse();
        assertThat(salario.has("alertaOrcamento")).isFalse();
    }

    @Test
    @DisplayName("MG-81 categoria sem orçamento no mês não devolve alertaOrcamento")
    void semOrcamentoNaoAlerta() throws Exception {
        var c = cenario(null);

        assertThat(json.readTree(despesa(c, "900.00", "2026-12-05", true).body()).has("alertaOrcamento")).isFalse();
    }

    @Test
    @DisplayName("MG-81 PUT que leva o status a ESTOURADO devolve alerta; voltar para OK não")
    void edicaoAlertaSoQuandoOStatusMudaParaAtencaoOuEstourado() throws Exception {
        var c = cenario("100.00");
        var criado = json.readTree(despesa(c, "10.00", "2026-12-05", true).body());
        var caminho = LANCAMENTOS + "/" + criado.path("id").asString();

        var estourou = json.readTree(editar(c, caminho, "120.00").body());
        var voltou = json.readTree(editar(c, caminho, "10.00").body());

        assertThat(estourou.path("alertaOrcamento").path("status").asString()).isEqualTo("ESTOURADO");
        assertThat(estourou.path("alertaOrcamento").path("percentual").decimalValue()).isEqualByComparingTo("120.00");
        assertThat(voltou.has("alertaOrcamento")).isFalse();
    }

    @Test
    @DisplayName("MG-81 parcelado devolve só o alerta do mês da primeira parcela")
    void parceladoAlertaOMesDaPrimeiraParcela() throws Exception {
        var c = cenario("100.00");

        var resposta = requisicao("POST", LANCAMENTOS, c.pessoa(), """
                {"tipo":"DESPESA","descricao":"TV","valor":300.00,"data":"2026-12-05","contaId":"%s",
                 "categoriaId":"%s","parcelas":3}""".formatted(c.conta(), c.mercado()));

        assertThat(resposta.statusCode()).isEqualTo(201);
        var alerta = json.readTree(resposta.body()).path("alertaOrcamento");
        assertThat(alerta.path("status").asString()).isEqualTo("ESTOURADO");
        assertThat(alerta.path("percentual").decimalValue()).isEqualByComparingTo("100.00");
    }

    private HttpResponse<String> despesa(Cenario c, String valor, String data, boolean pago) throws Exception {
        return requisicao("POST", LANCAMENTOS, c.pessoa(), """
                {"tipo":"DESPESA","descricao":"Teste","valor":%s,"data":"%s","contaId":"%s","categoriaId":"%s",
                 "pago":%s}""".formatted(valor, data, c.conta(), c.mercado(), pago));
    }

    private HttpResponse<String> editar(Cenario c, String caminho, String valor) throws Exception {
        return requisicao("PUT", caminho, c.pessoa(), """
                {"descricao":"Teste","valor":%s,"data":"2026-12-05","contaId":"%s","categoriaId":"%s"}"""
                .formatted(valor, c.conta(), c.mercado()));
    }

    private String categoria(Pessoa pessoa, String tipo, String nome) throws Exception {
        var resposta = requisicao("GET", CATEGORIAS + "?tipo=" + tipo, pessoa, null);
        for (JsonNode categoria : json.readTree(resposta.body())) {
            if (categoria.path("nome").asString().equals(nome)) {
                return categoria.path("id").asString();
            }
        }
        throw new AssertionError("Categoria padrão " + nome + " não encontrada");
    }

    private String id(HttpResponse<String> resposta) throws Exception {
        assertThat(resposta.statusCode()).isEqualTo(201);
        return json.readTree(resposta.body()).path("id").asString();
    }

    private HttpResponse<String> requisicao(String metodo, String caminho, Pessoa pessoa, String corpo)
            throws Exception {
        return new ClienteDaApi(porta).requisicao(metodo, caminho, pessoa.access(), corpo);
    }
}
