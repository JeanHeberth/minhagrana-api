package com.br.minhagranaapi.shared.erro;

/** Recurso inexistente ou de outro usuário (RN05). Responde 404. */
public class RecursoNaoEncontradoException extends MinhaGranaException {

    public RecursoNaoEncontradoException(String mensagem) {
        super(TipoDeErro.NAO_ENCONTRADO, mensagem);
    }
}
