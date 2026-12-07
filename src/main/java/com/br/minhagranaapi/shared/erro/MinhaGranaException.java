package com.br.minhagranaapi.shared.erro;

/** Base das exceções de negócio que viram Problem Details com o tipo do contrato. */
public abstract class MinhaGranaException extends RuntimeException {

    private final transient TipoDeErro tipo;

    MinhaGranaException(TipoDeErro tipo, String mensagem) {
        super(mensagem);
        this.tipo = tipo;
    }

    TipoDeErro tipo() {
        return tipo;
    }
}
