package com.br.minhagranaapi.usuario.api;

import com.br.minhagranaapi.shared.seguranca.SenhaRn02;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;

public record TrocarSenhaRequest(
        @Schema(format = "password")
        @NotEmpty(message = "é obrigatória")
        String senhaAtual,

        @Schema(format = "password", minLength = 8, maxLength = 64)
        @NotEmpty(message = "é obrigatória")
        @Pattern(regexp = SenhaRn02.REGEX, message = SenhaRn02.MENSAGEM)
        String novaSenha) {

    @Override
    public String toString() {
        return "TrocarSenhaRequest";
    }
}
