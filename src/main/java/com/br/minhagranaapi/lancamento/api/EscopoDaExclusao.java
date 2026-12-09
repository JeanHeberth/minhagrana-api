package com.br.minhagranaapi.lancamento.api;

/** Escopo do DELETE /lancamentos/{id}, só para parcelas (contrato). FUTURAS e TODAS chegam no MG-73 (decisão D6). */
public enum EscopoDaExclusao {
    ESTA,
    FUTURAS,
    TODAS
}
