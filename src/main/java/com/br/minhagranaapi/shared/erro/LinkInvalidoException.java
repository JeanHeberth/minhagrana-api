package com.br.minhagranaapi.shared.erro;

/** Token de recuperação inválido, expirado ou já usado (RN15). Responde 400 sem dizer qual dos casos. */
public class LinkInvalidoException extends MinhaGranaException {

    public LinkInvalidoException() {
        super(TipoDeErro.DADOS_INVALIDOS, "Link inválido ou expirado");
    }
}
