package com.br.minhagranaapi.relatorio.api;

import io.swagger.v3.oas.annotations.media.Schema;

/** Parâmetro de GET /relatorios/evolucao. Só 6 ou 12 são aceitos; a conferência é do serviço. */
public record EvolucaoRequest(
        @Schema(allowableValues = {"6", "12"}, defaultValue = "6")
        Integer meses) {
}
