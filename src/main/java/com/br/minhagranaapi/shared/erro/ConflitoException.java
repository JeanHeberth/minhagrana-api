package com.br.minhagranaapi.shared.erro;

/** Conflito com o estado atual, como duplicidade ou vínculos. Responde 409. */
public class ConflitoException extends MinhaGranaException {

    public ConflitoException(String mensagem) {
        super(TipoDeErro.CONFLITO, mensagem);
    }
}
