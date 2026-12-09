package com.br.minhagranaapi.lancamento.api;

import com.br.minhagranaapi.lancamento.service.TransferenciaCriada;

/** Schema Transferencia do contrato: o id é o transferenciaId dos dois lançamentos. */
public record TransferenciaResponse(String id, LancamentoResponse saida, LancamentoResponse entrada) {

    static TransferenciaResponse de(TransferenciaCriada criada) {
        return new TransferenciaResponse(criada.id(), LancamentoResponse.de(criada.saida()),
                LancamentoResponse.de(criada.entrada()));
    }
}
