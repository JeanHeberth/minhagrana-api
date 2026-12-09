package com.br.minhagranaapi.lancamento.domain;

/** Escopo do DELETE /lancamentos/{id}, só para parcelas (contrato). ESTA é o padrão; FUTURAS usa o número da parcela e TODAS o grupo restante (MG-73). */
public enum EscopoDaExclusao {
    ESTA,
    FUTURAS,
    TODAS
}
