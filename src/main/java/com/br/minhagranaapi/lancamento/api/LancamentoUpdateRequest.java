package com.br.minhagranaapi.lancamento.api;

import com.br.minhagranaapi.lancamento.service.EdicaoDeLancamento;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;

/** Corpo do PUT /lancamentos/{id} (LancamentoUpdateRequest no contrato). O tipo não muda na edição. */
public record LancamentoUpdateRequest(
        @Schema(example = "Mercado do mês", minLength = 1, maxLength = 120) @DescricaoDoLancamento String descricao,
        @Schema(example = "452.37") @ValorRn03 BigDecimal valor,
        @Schema(example = "2027-01-10") @DataDoLancamento LocalDate data,
        @Schema(pattern = LancamentoRequest.OBJECT_ID) @IdObrigatorio String contaId,
        @Schema(pattern = LancamentoRequest.OBJECT_ID) @IdObrigatorio String categoriaId) {

    EdicaoDeLancamento paraEdicao() {
        return new EdicaoDeLancamento(descricao, valor, data, contaId, categoriaId);
    }
}
