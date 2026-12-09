package com.br.minhagranaapi.lancamento.api;

import com.br.minhagranaapi.lancamento.domain.Parcelamento;
import io.swagger.v3.oas.annotations.media.Schema;

/** Schema Parcelamento do contrato. */
@Schema(name = "Parcelamento")
public record ParcelamentoResponse(String id, int numero, int total) {

    static ParcelamentoResponse de(Parcelamento parcelamento) {
        return parcelamento == null ? null
                : new ParcelamentoResponse(parcelamento.grupoId(), parcelamento.numero(), parcelamento.total());
    }
}
