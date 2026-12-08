package com.br.minhagranaapi.conta.api;

import com.br.minhagranaapi.conta.domain.TipoConta;
import com.br.minhagranaapi.conta.service.DadosDaConta;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/** Corpo do POST e do PUT de /contas (ContaRequest no contrato). */
public record ContaRequest(
        @Schema(example = "Nubank", minLength = 1, maxLength = 60)
        @NotBlank(message = "é obrigatório")
        @Size(max = 60, message = "deve ter no máximo 60 caracteres")
        String nome,

        @Schema(example = "CORRENTE")
        @NotNull(message = "é obrigatório")
        TipoConta tipo,

        @Schema(example = "1500.00", description = "Saldo na data de criação. Pode ser negativo (cartão de crédito). "
                + "Duas casas decimais.")
        @NotNull(message = "é obrigatório")
        @Digits(integer = 9, fraction = 2, message = "deve ter no máximo 9 dígitos inteiros e 2 casas decimais")
        BigDecimal saldoInicial,

        @Schema(example = "#12805C", pattern = "^#[0-9A-Fa-f]{6}$")
        @Pattern(regexp = "^#[0-9A-Fa-f]{6}$", message = "deve estar no formato #RRGGBB")
        String cor) {

    DadosDaConta paraDados() {
        return new DadosDaConta(nome, tipo, saldoInicial, cor);
    }
}
