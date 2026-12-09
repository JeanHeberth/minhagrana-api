package com.br.minhagranaapi.lancamento.api;

import com.br.minhagranaapi.lancamento.domain.EscopoDaExclusao;
import io.swagger.v3.oas.annotations.media.Schema;

/** Parâmetro de consulta do DELETE /lancamentos/{id}. Escopo fora do enum responde 400 no campo escopo. */
public record ExclusaoRequest(
        @Schema(description = "Só para parcelas: esta, esta e as futuras, ou todas.", defaultValue = "ESTA")
        EscopoDaExclusao escopo) {
}
