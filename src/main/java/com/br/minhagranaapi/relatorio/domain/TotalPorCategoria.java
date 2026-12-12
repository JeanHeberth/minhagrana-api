package com.br.minhagranaapi.relatorio.domain;

import java.math.BigDecimal;

/** Soma dos lançamentos pagos de uma categoria no período. */
public record TotalPorCategoria(String categoriaId, BigDecimal valor) {
}
