package com.br.minhagranaapi.usuario.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AtualizarUsuarioRequest(
        @NotBlank(message = "é obrigatório")
        @Size(min = 2, max = 100, message = "deve ter de 2 a 100 caracteres")
        String nome) {
}
