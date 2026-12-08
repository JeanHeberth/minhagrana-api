package com.br.minhagranaapi.auth.api;

import com.br.minhagranaapi.auth.service.TokensDaSessao;

record TokenResponse(String accessToken, String refreshToken, String tokenType, long expiresIn) {

    static TokenResponse de(TokensDaSessao tokens) {
        return new TokenResponse(tokens.accessToken(), tokens.refreshToken(), "Bearer", tokens.expiresIn());
    }

    @Override
    public String toString() {
        return "TokenResponse[expiresIn=" + expiresIn + "]";
    }
}
