package com.br.minhagranaapi.relatorio.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.br.minhagranaapi.lancamento.domain.TipoLancamento;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

/** HU-18 (MG-89): formato do CSV conforme a RESPOSTA-DE-REGRA do PO. */
class CsvDeLancamentosTest {

    private static final byte[] BOM = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};

    private static LinhaCsv linha(String descricao, String conta, String categoria, String valor, boolean pago) {
        return new LinhaCsv("2027-01-10", descricao, conta, categoria, TipoLancamento.DESPESA, new BigDecimal(valor),
                pago);
    }

    private static String texto(byte[] bytes) {
        return new String(bytes, 3, bytes.length - 3, StandardCharsets.UTF_8);
    }

    @Test
    void comecaComBomUtf8() {
        var bytes = CsvDeLancamentos.formatar(List.of());

        assertThat(bytes).startsWith(BOM);
    }

    @Test
    void semLancamentosTrazSoOCabecalhoComCrlf() {
        assertThat(texto(CsvDeLancamentos.formatar(List.of())))
                .isEqualTo("data;descricao;conta;categoria;tipo;valor;pago\r\n");
    }

    @Test
    void formataDataValorETipoPago() {
        var csv = texto(CsvDeLancamentos.formatar(List.of(
                linha("Mercado do mês", "Nubank", "Mercado", "452.3", true),
                new LinhaCsv("2027-02-01", "Salário", "Inter", "Salário", TipoLancamento.RECEITA,
                        new BigDecimal("8500"), false))));

        assertThat(csv).isEqualTo("""
                data;descricao;conta;categoria;tipo;valor;pago\r
                10/01/2027;Mercado do mês;Nubank;Mercado;DESPESA;452,30;sim\r
                01/02/2027;Salário;Inter;Salário;RECEITA;8500,00;não\r
                """);
    }

    @Test
    void valorGrandeNaoTemSeparadorDeMilhar() {
        var csv = texto(CsvDeLancamentos.formatar(List.of(linha("Carro", "Nubank", "Veículo", "1234567.891", true))));

        assertThat(csv).contains(";DESPESA;1234567,89;sim\r\n");
    }

    @Test
    void campoComPontoEVirgulaAspasOuQuebraDeLinhaVaiEntreAspas() {
        var csv = texto(CsvDeLancamentos.formatar(List.of(
                linha("a;b", "Nubank", "Mercado", "1", true),
                linha("diz \"oi\"", "Nubank", "Mercado", "1", true),
                linha("linha1\nlinha2", "Nubank", "Mercado", "1", true),
                linha("linha1\rlinha2", "Nubank", "Mercado", "1", true))));

        assertThat(csv).contains("10/01/2027;\"a;b\";Nubank")
                .contains("10/01/2027;\"diz \"\"oi\"\"\";Nubank")
                .contains("10/01/2027;\"linha1\nlinha2\";Nubank")
                .contains("10/01/2027;\"linha1\rlinha2\";Nubank");
    }

    @Test
    void textoQueComecaComCaractereDeFormulaRecebeApostrofo() {
        var csv = texto(CsvDeLancamentos.formatar(List.of(
                linha("=SOMA(A1)", "+conta", "-cat", "1", true),
                linha("@alvo", "\tTab", "Normal-ok", "1", true))));

        assertThat(csv).contains("10/01/2027;'=SOMA(A1);'+conta;'-cat;DESPESA;1,00;sim\r\n")
                .contains("10/01/2027;'@alvo;'\tTab;Normal-ok;DESPESA;1,00;sim\r\n");
    }

    @Test
    void apostrofoVemAntesDoEscapeQuandoOCampoPrecisaDeAspas() {
        var csv = texto(CsvDeLancamentos.formatar(List.of(linha("=1;2", "Nubank", "Mercado", "1", true))));

        assertThat(csv).contains("10/01/2027;\"'=1;2\";Nubank");
    }

    @Test
    void categoriaAusenteSaiVazia() {
        var csv = texto(CsvDeLancamentos.formatar(List.of(linha("Sem cat", "Nubank", null, "1", true))));

        assertThat(csv).contains(";Nubank;;DESPESA;");
    }
}
