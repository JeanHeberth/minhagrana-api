package com.br.minhagranaapi.lancamento.api;

import com.br.minhagranaapi.lancamento.service.NovaTransferencia;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

/** Corpo do POST /transferencias (TransferenciaRequest no contrato). */
public record TransferenciaRequest(
        @Schema(example = "665f1c2a9b1e8a3d4c5b6a10", pattern = LancamentoRequest.OBJECT_ID)
        @IdObrigatorio
        String contaOrigemId,

        @Schema(example = "665f1c2a9b1e8a3d4c5b6a11", pattern = LancamentoRequest.OBJECT_ID)
        @IdObrigatorio
        String contaDestinoId,

        @Schema(example = "500.00", description = "Valor em reais, maior que zero e com no máximo 2 casas (RN03).")
        @ValorRn03
        BigDecimal valor,

        @Schema(example = "2027-01-08", description = "Data AAAA-MM-DD entre 2000-01-01 e hoje + 5 anos (RN14).")
        @DataDoLancamento
        LocalDate data,

        @Schema(example = "Reserva de emergência", maxLength = 120, defaultValue = "Transferência",
                description = "Ausente, vazia ou em branco vira Transferência; o limite vale antes de remover espaços.")
        @Size(max = 120, message = "deve ter no máximo 120 caracteres")
        String descricao) {

    NovaTransferencia paraNovaTransferencia() {
        return new NovaTransferencia(contaOrigemId, contaDestinoId, valor, data, descricao);
    }
}
