package com.br.minhagranaapi.orcamento.domain;

import com.br.minhagranaapi.lancamento.domain.Referencia;
import java.math.BigDecimal;
import java.math.RoundingMode;

/** Orçamento com o já gasto da categoria no mês, o percentual do limite (2 casas) e o status (RN13). */
public record OrcamentoComGasto(Orcamento orcamento, Referencia categoria, BigDecimal gasto, BigDecimal percentual,
        StatusOrcamento status) {

    private static final BigDecimal CEM = BigDecimal.valueOf(100);

    public static OrcamentoComGasto de(Orcamento orcamento, Referencia categoria, BigDecimal gasto) {
        var gastoComDuasCasas = gasto.setScale(2, RoundingMode.HALF_EVEN);
        var percentual = gastoComDuasCasas.multiply(CEM).divide(orcamento.getValorLimite(), 2, RoundingMode.HALF_EVEN);
        return new OrcamentoComGasto(orcamento, categoria, gastoComDuasCasas, percentual,
                StatusOrcamento.de(percentual));
    }
}
