package com.br.minhagranaapi.shared.seguranca;

import java.nio.charset.StandardCharsets;

public final class SenhaRn02 {

    public static final String REGEX = "^(?=.*[A-Za-z])(?=.*\\d).{8,64}$";
    public static final String MENSAGEM = "deve ter de 8 a 64 caracteres, com ao menos uma letra e um número";

    private SenhaRn02() {
    }

    public static boolean aceitaPeloBCrypt(String senha) {
        return senha.getBytes(StandardCharsets.UTF_8).length <= 72;
    }
}
