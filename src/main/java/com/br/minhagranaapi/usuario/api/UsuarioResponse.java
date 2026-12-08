package com.br.minhagranaapi.usuario.api;

import com.br.minhagranaapi.usuario.domain.Usuario;
import java.time.Instant;

/** Schema Usuario do contrato. Nunca carrega senha nem hash. */
public record UsuarioResponse(String id, String nome, String email, Instant criadoEm, Instant atualizadoEm) {

    public static UsuarioResponse de(Usuario usuario) {
        return new UsuarioResponse(usuario.getId(), usuario.getNome(), usuario.getEmail(),
                usuario.getCriadoEm(), usuario.getAtualizadoEm());
    }
}
