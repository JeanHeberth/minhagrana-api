package com.br.minhagranaapi.orcamento.domain;

import com.br.minhagranaapi.lancamento.domain.Referencia;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;

/**
 * Orçamento com o já gasto da categoria no mês, o percentual do limite (2 casas, HALF_UP) e o status (RN13). O
 * status sai do percentual exato, sem arredondar antes de comparar.
 */
public record OrcamentoComGasto(Orcamento orcamento, Referencia categoria, BigDecimal gasto, BigDecimal percentual,
        StatusOrcamento status) {

    private static final BigDecimal CEM = BigDecimal.valueOf(100);

    public static OrcamentoComGasto de(Orcamento orcamento, Referencia categoria, BigDecimal gasto) {
        var gastoComDuasCasas = gasto.setScale(2, RoundingMode.HALF_EVEN);
        var limite = orcamento.getValorLimite();
        var exato = gastoComDuasCasas.multiply(CEM).divide(limite, MathContext.DECIMAL128);
        return new OrcamentoComGasto(orcamento, categoria, gastoComDuasCasas,
                exato.setScale(2, RoundingMode.HALF_UP), StatusOrcamento.de(exato));
    }

    /** Alerta do lançamento (HU-16): existe só quando o status é ATENCAO ou ESTOURADO. */
    public AlertaOrcamento comoAlerta() {
        return new AlertaOrcamento(categoria.nome(), percentual, status);
    }
}
