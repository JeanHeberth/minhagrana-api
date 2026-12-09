package com.br.minhagranaapi.lancamento.service;

import com.br.minhagranaapi.lancamento.domain.LancamentoDetalhado;

/** Transferência gravada: o id é o transferenciaId que liga os dois lançamentos (RN10). */
public record TransferenciaCriada(String id, LancamentoDetalhado saida, LancamentoDetalhado entrada) {
}
