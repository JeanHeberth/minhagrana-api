package com.br.minhagranaapi.orcamento.api;

import com.br.minhagranaapi.lancamento.api.ValorRn03;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;

/** Corpo do PUT /orcamentos/{id}: só o limite muda (OrcamentoUpdateRequest no contrato). */
public record OrcamentoUpdateRequest(
        @Schema(example = "1500.00", description = "Limite em reais, maior que zero e com no máximo 2 casas (RN03).")
        @ValorRn03
        BigDecimal valorLimite) {
}
