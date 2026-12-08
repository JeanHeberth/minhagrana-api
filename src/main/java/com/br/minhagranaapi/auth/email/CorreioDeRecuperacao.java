package com.br.minhagranaapi.auth.email;

/** Envia o link de redefinição de senha ao usuário. */
public interface CorreioDeRecuperacao {

    void enviarLink(String email, String nome, String link);
}
