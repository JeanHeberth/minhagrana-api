package com.br.minhagranaapi.auth.repository;

import com.br.minhagranaapi.auth.domain.TokenRecuperacao;
import com.br.minhagranaapi.usuario.domain.Usuario;
import java.time.Instant;
import org.bson.types.ObjectId;
import org.springframework.stereotype.Repository;

@Repository
public class RecuperacaoSenhaRepository {

    public Usuario buscarUsuario(String email) {
        return null;
    }

    public void inserir(TokenRecuperacao token) {
    }

    public TokenRecuperacao consumir(String tokenHash, Instant agora) {
        return null;
    }

    public void trocarSenha(ObjectId usuarioId, String senhaHash, Instant agora) {
    }

    public void revogarSessoesETokens(ObjectId usuarioId, Instant agora) {
    }
}
