package com.br.minhagranaapi.relatorio.api;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Pattern;

/** Parâmetro de consulta de GET /dashboard. Nulo usa o mês atual (America/Sao_Paulo). */
public record DashboardRequest(
        @Schema(example = "2027-01", pattern = DashboardRequest.PADRAO,
                description = "Padrão: mês atual (America/Sao_Paulo).")
        @Pattern(regexp = DashboardRequest.PADRAO, message = "deve estar no formato AAAA-MM")
        String mes) {

    static final String PADRAO = "^\\d{4}-(0[1-9]|1[0-2])$";
}
