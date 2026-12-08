package com.br.minhagranaapi.lancamento.domain;

/** TipoLancamento do contrato. Transferências (MG-69) geram os dois últimos. */
public enum TipoLancamento {
    RECEITA,
    DESPESA,
    TRANSFERENCIA_SAIDA,
    TRANSFERENCIA_ENTRADA
}
