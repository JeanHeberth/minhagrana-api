package com.br.minhagranaapi.shared.erro;

public class DadosInvalidosException extends MinhaGranaException {

    public DadosInvalidosException(String mensagem) {
        super(TipoDeErro.DADOS_INVALIDOS, mensagem);
    }
}
