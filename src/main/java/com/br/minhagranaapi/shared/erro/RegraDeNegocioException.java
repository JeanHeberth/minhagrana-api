package com.br.minhagranaapi.shared.erro;

/** Regra de negócio violada. Responde 422. */
public class RegraDeNegocioException extends MinhaGranaException {

    public RegraDeNegocioException(String mensagem) {
        super(TipoDeErro.REGRA_DE_NEGOCIO, mensagem);
    }
}
