package com.br.minhagranaapi.shared.erro;

public class LinkInvalidoException extends MinhaGranaException {

    public LinkInvalidoException() {
        super(TipoDeErro.ERRO_INTERNO, "");
    }
}
