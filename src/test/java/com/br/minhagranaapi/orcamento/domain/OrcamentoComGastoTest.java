package com.br.minhagranaapi.orcamento.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.br.minhagranaapi.lancamento.domain.Referencia;
import java.math.BigDecimal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** RN13 (MG-81): limites exatos do status, calculado sobre o percentual exato, e percentual com 2 casas HALF_UP. */
class OrcamentoComGastoTest {

    private static OrcamentoComGasto calcular(String limite, String gasto) {
        var orcamento = new Orcamento();
        orcamento.setValorLimite(new BigDecimal(limite));
        return OrcamentoComGasto.de(orcamento, new Referencia("665f1c2a9b1e8a3d4c5b6a20", "Mercado"),
                new BigDecimal(gasto));
    }

    @Test
    @DisplayName("MG-81 / TS-001 a TS-004 limites de 79,99%, 80%, 99,99% e 100%")
    void limitesExatosDoStatus() {
        assertThat(calcular("100.00", "79.99").status()).isEqualTo(StatusOrcamento.OK);
        assertThat(calcular("100.00", "80.00").status()).isEqualTo(StatusOrcamento.ATENCAO);
        assertThat(calcular("100.00", "99.99").status()).isEqualTo(StatusOrcamento.ATENCAO);
        assertThat(calcular("100.00", "100.00").status()).isEqualTo(StatusOrcamento.ESTOURADO);
        assertThat(calcular("100.00", "250.00").status()).isEqualTo(StatusOrcamento.ESTOURADO);
    }

    @Test
    void statusUsaOPercentualExatoSemArredondarAntes() {
        var quaseOitenta = calcular("3000.00", "2399.85");

        assertThat(quaseOitenta.percentual().toPlainString()).isEqualTo("80.00");
        assertThat(quaseOitenta.status()).isEqualTo(StatusOrcamento.OK);
        var quaseCem = calcular("3000.00", "2999.85");
        assertThat(quaseCem.percentual().toPlainString()).isEqualTo("100.00");
        assertThat(quaseCem.status()).isEqualTo(StatusOrcamento.ATENCAO);
    }

    @Test
    void percentualArredondaMetadeParaCima() {
        assertThat(calcular("3000.00", "0.15").percentual().toPlainString()).isEqualTo("0.01");
        assertThat(calcular("1350.00", "1142.37").percentual().toPlainString()).isEqualTo("84.62");
    }
}
