package com.br.minhagranaapi.auth.api;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Corpo do POST /auth/redefinir-senha. A nova senha segue a RN02. */
public record RedefinirSenhaRequest(
        @Schema(description = "Token recebido no link do e-mail.")
        @NotBlank(message = "é obrigatório")
        @Size(max = 128, message = "deve ter no máximo 128 caracteres")
        String token,

        @Schema(example = "NovaSenha123", format = "password",
                description = "De 8 a 64 caracteres, com ao menos uma letra e um número (RN02).")
        @NotNull(message = "é obrigatório")
        @Size(min = 8, max = 64, message = CadastroRequest.SenhaRn02.MENSAGEM)
        @Pattern(regexp = CadastroRequest.SenhaRn02.REGEX, message = CadastroRequest.SenhaRn02.MENSAGEM)
        String novaSenha) {

    /** Token e senha nunca vão para log (RNF03). */
    @Override
    public String toString() {
        return "RedefinirSenhaRequest[]";
    }
}
