package com.br.minhagranaapi.orcamento.domain;

import com.br.minhagranaapi.lancamento.domain.Referencia;
import java.math.BigDecimal;

/** Orçamento com o já gasto da categoria no mês, o percentual do limite (2 casas) e o status (RN13). */
public record OrcamentoComGasto(Orcamento orcamento, Referencia categoria, BigDecimal gasto, BigDecimal percentual,
        StatusOrcamento status) {

    public static OrcamentoComGasto de(Orcamento orcamento, Referencia categoria, BigDecimal gasto) {
        throw new UnsupportedOperationException();
    }
}
