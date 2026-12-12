package com.br.minhagranaapi.orcamento.api;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** Parâmetros de consulta de POST /orcamentos/copiar: mês de origem e de destino, que devem ser diferentes. */
public record CopiaDeOrcamentosRequest(
        @Schema(example = "2027-01", pattern = Meses.PADRAO, description = "Mês de origem.")
        @NotNull(message = "é obrigatório")
        @Pattern(regexp = Meses.PADRAO, message = Meses.MENSAGEM)
        String de,

        @Schema(example = "2027-02", pattern = Meses.PADRAO, description = "Mês de destino, diferente da origem.")
        @NotNull(message = "é obrigatório")
        @Pattern(regexp = Meses.PADRAO, message = Meses.MENSAGEM)
        String para) {
}
