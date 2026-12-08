package com.br.minhagranaapi.auth.api;

import com.br.minhagranaapi.auth.service.NovoUsuario;
import com.br.minhagranaapi.shared.seguranca.SenhaRn02;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Corpo do POST /auth/cadastro (CadastroRequest no contrato). */
public record CadastroRequest(
        @Schema(example = "Usuário Teste")
        @NotBlank(message = "é obrigatório")
        @Size(min = 2, max = 100, message = "deve ter de 2 a 100 caracteres")
        String nome,

        @Schema(example = "qa1@minhagrana.test")
        @NotBlank(message = "é obrigatório")
        @Email(message = "deve ser um e-mail válido")
        @Size(max = 254, message = "deve ter no máximo 254 caracteres")
        String email,

        @Schema(example = "Senha123", format = "password",
                description = "De 8 a 64 caracteres, com ao menos uma letra e um número (RN02).")
        @NotNull(message = "é obrigatório")
        @Size(min = 8, max = 64, message = SenhaRn02.MENSAGEM)
        @Pattern(regexp = SenhaRn02.REGEX, message = SenhaRn02.MENSAGEM)
        String senha) {

    NovoUsuario paraNovoUsuario() {
        return new NovoUsuario(nome, email, senha);
    }

    /** A senha nunca vai para log (RNF03). */
    @Override
    public String toString() {
        return "CadastroRequest[nome=" + nome + "]";
    }

}
