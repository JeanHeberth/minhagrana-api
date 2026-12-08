package com.br.minhagranaapi.lancamento.api;

import com.br.minhagranaapi.lancamento.domain.TipoLancamento;

/** Tipos aceitos no POST /lancamentos (LancamentoRequest.tipo). Transferências têm endpoint próprio (MG-69). */
public enum TipoDoNovoLancamento {
    RECEITA(TipoLancamento.RECEITA),
    DESPESA(TipoLancamento.DESPESA);

    private final TipoLancamento tipo;

    TipoDoNovoLancamento(TipoLancamento tipo) {
        this.tipo = tipo;
    }

    TipoLancamento tipo() {
        return tipo;
    }
}
