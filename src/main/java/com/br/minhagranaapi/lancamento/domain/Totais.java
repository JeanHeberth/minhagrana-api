package com.br.minhagranaapi.lancamento.domain;

import java.math.BigDecimal;

/** Schema Totais do contrato: receitas, despesas e resultado do filtro, sem transferências, com duas casas. */
public record Totais(BigDecimal receitas, BigDecimal despesas, BigDecimal resultado) {
}
