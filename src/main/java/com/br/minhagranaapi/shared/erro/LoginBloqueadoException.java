package com.br.minhagranaapi.shared.erro;

public class LoginBloqueadoException extends MinhaGranaException {

    private final long segundosRestantes;

    public LoginBloqueadoException(long segundosRestantes) {
        super(TipoDeErro.MUITAS_TENTATIVAS, "Tente novamente após o período de bloqueio.");
        this.segundosRestantes = segundosRestantes;
    }

    public long segundosRestantes() {
        return segundosRestantes;
    }
}
