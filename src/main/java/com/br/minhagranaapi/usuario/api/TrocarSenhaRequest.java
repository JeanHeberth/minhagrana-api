package com.br.minhagranaapi.usuario.api;

import com.br.minhagranaapi.shared.seguranca.SenhaRn02;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record TrocarSenhaRequest(
        @Schema(format = "password")
        @NotEmpty(message = "é obrigatória")
        String senhaAtual,

        @Schema(format = "password")
        @NotEmpty(message = "é obrigatória")
        @Size(min = 8, max = 64, message = SenhaRn02.MENSAGEM)
        @Pattern(regexp = SenhaRn02.REGEX, message = SenhaRn02.MENSAGEM)
        String novaSenha) {

    @Override
    public String toString() {
        return "TrocarSenhaRequest";
    }
}
