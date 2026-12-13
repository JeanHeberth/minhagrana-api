package com.br.minhagranaapi.categoria.api;

import com.br.minhagranaapi.categoria.domain.TipoCategoria;
import com.br.minhagranaapi.categoria.service.DadosDaCategoria;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Corpo do POST e do PUT de /categorias (CategoriaRequest no contrato). */
public record CategoriaRequest(
        @Schema(example = "Pets", minLength = 1, maxLength = 40)
        @NotBlank(message = "é obrigatório")
        @Size(max = 40, message = "deve ter no máximo 40 caracteres")
        String nome,

        @Schema(example = "DESPESA")
        @NotNull(message = "é obrigatório")
        TipoCategoria tipo,

        @Schema(example = "shopping_cart", maxLength = 40, pattern = "^[a-z0-9_]+$",
                description = "Opcional. Nome do ícone do Material Symbols (decisão P4 do MG-53). Omitido na criação, "
                + "grava \"category\"; no PUT, mantém o valor atual.")
        @Size(max = 40, message = "deve ter no máximo 40 caracteres")
        @Pattern(regexp = "^[a-z0-9_]+$", message = "deve ter só letras minúsculas, números e _")
        String icone,

        @Schema(example = "#2E7D32", pattern = "^#[0-9A-Fa-f]{6}$",
                description = "Opcional. Cor #RRGGBB (D2 do MG-135), gravada como enviada. Omitida na criação, "
                + "grava \"#9E9E9E\"; no PUT, mantém o valor atual.")
        @Pattern(regexp = "^#[0-9A-Fa-f]{6}$", message = "deve estar no formato #RRGGBB")
        String cor) {

    DadosDaCategoria paraDados() {
        return new DadosDaCategoria(nome, tipo, icone, cor);
    }
}
