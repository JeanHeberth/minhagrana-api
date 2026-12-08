package com.br.minhagranaapi.shared.erro;

/** Operação proibida para o recurso, como alterar categoria padrão (RN08). Responde 403. */
public class OperacaoNaoPermitidaException extends MinhaGranaException {

    public OperacaoNaoPermitidaException(String mensagem) {
        super(TipoDeErro.OPERACAO_NAO_PERMITIDA, mensagem);
    }
}
