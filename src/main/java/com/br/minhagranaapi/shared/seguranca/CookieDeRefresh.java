package com.br.minhagranaapi.shared.seguranca;

import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

@Component
public class CookieDeRefresh {

    public static final String NOME = "refreshToken";

    private final String caminho;
    private final boolean seguro;

    public CookieDeRefresh(@Value("${minhagrana.api.prefixo}${minhagrana.api.rotas.auth}") String caminho,
            @Value("${minhagrana.auth.cookie-seguro}") boolean seguro) {
        this.caminho = caminho;
        this.seguro = seguro;
    }

    public String criar(String token, Duration idade) {
        return ResponseCookie.from(NOME, token).path(caminho).httpOnly(true)
                .secure(seguro).sameSite("Strict").maxAge(idade).build().toString();
    }

    public String remover() {
        return criar("", Duration.ZERO);
    }
}
