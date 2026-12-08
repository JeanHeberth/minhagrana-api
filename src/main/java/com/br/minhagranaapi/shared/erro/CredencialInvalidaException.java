package com.br.minhagranaapi.shared.erro;

public class CredencialInvalidaException extends MinhaGranaException {

    public CredencialInvalidaException() {
        super(TipoDeErro.NAO_AUTENTICADO, "Credenciais inválidas.");
    }
}
