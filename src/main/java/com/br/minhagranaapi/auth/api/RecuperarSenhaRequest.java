package com.br.minhagranaapi.auth.api;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Corpo do POST /auth/recuperar-senha. */
public record RecuperarSenhaRequest(
        @Schema(example = "qa1@minhagrana.test")
        @NotBlank(message = "é obrigatório")
        @Email(message = "deve ser um e-mail válido")
        @Size(max = 254, message = "deve ter no máximo 254 caracteres")
        String email) {
}
