package com.br.minhagranaapi.shared.seguranca;

import jakarta.servlet.ServletContext;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

@Component
public class CookieDeRefresh {

    public static final String NOME = "refreshToken";

    private final String caminho;
    private final boolean seguro;

    /**
     * O contexto de publicação vem do contêiner: no WAR em Tomcat externo, {@code server.servlet.context-path} não
     * vale, e sem ele no Path o navegador não devolve o cookie.
     */
    public CookieDeRefresh(ServletContext contexto,
            @Value("${minhagrana.api.prefixo}${minhagrana.api.rotas.auth}") String rota,
            @Value("${minhagrana.auth.cookie-seguro}") boolean seguro) {
        this.caminho = contexto.getContextPath() + rota;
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
