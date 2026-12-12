package com.br.minhagranaapi.orcamento.api;

import com.br.minhagranaapi.lancamento.api.IdObrigatorio;
import com.br.minhagranaapi.lancamento.api.ValorRn03;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.math.BigDecimal;

/** Corpo do POST /orcamentos (OrcamentoRequest no contrato). */
public record OrcamentoRequest(
        @Schema(example = "665f1c2a9b1e8a3d4c5b6a20", pattern = "^[0-9a-f]{24}$",
                description = "Categoria de despesa (RN12).")
        @IdObrigatorio
        String categoriaId,

        @Schema(example = "2027-01", pattern = Meses.PADRAO)
        @NotNull(message = "é obrigatório")
        @Pattern(regexp = Meses.PADRAO, message = Meses.MENSAGEM)
        String mes,

        @Schema(example = "1350.00", description = "Limite em reais, maior que zero e com no máximo 2 casas (RN03).")
        @ValorRn03
        BigDecimal valorLimite) {
}
