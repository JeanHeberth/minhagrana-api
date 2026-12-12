package com.br.minhagranaapi.orcamento.api;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Pattern;

/** Parâmetro de consulta de GET /orcamentos. Nulo usa o mês atual (America/Sao_Paulo). */
public record ListagemOrcamentosRequest(
        @Schema(example = "2027-01", pattern = Meses.PADRAO, description = "Padrão: mês atual (America/Sao_Paulo).")
        @Pattern(regexp = Meses.PADRAO, message = Meses.MENSAGEM)
        String mes) {
}
