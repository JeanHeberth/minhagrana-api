package com.br.minhagranaapi.usuario.api;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;

public record ExcluirUsuarioRequest(
        @Schema(format = "password")
        @NotEmpty(message = "é obrigatória")
        String senha) {

    @Override
    public String toString() {
        return "ExcluirUsuarioRequest";
    }
}
