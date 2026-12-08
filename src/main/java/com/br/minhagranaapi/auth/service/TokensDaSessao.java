package com.br.minhagranaapi.auth.service;

public record TokensDaSessao(String accessToken, String refreshToken, long expiresIn) {

    @Override
    public String toString() {
        return "TokensDaSessao[expiresIn=" + expiresIn + "]";
    }
}
