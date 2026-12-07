package com.br.minhagranaapi.auth.service;

/** Dados de entrada do cadastro, já validados na fronteira HTTP. */
public record NovoUsuario(String nome, String email, String senha) {

    /** A senha nunca vai para log (RNF03). */
    @Override
    public String toString() {
        return "NovoUsuario[nome=" + nome + "]";
    }
}
