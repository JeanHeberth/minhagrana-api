package com.br.minhagranaapi.lancamento.domain;

/** Lançamento com os nomes da conta e da categoria, montados no serviço (seção 5.2). */
public record LancamentoDetalhado(Lancamento lancamento, Referencia conta, Referencia categoria) {
}
