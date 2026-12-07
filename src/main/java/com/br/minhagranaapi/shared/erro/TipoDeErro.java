package com.br.minhagranaapi.shared.erro;

import java.net.URI;
import org.springframework.http.HttpStatus;

/** Tipos de erro do contrato (components.responses em minhagrana-openapi.yaml). */
enum TipoDeErro {

    DADOS_INVALIDOS("dados-inválidos", "Dados inválidos", HttpStatus.BAD_REQUEST),
    NAO_AUTENTICADO("não-autenticado", "Não autenticado", HttpStatus.UNAUTHORIZED),
    OPERACAO_NAO_PERMITIDA("operação-não-permitida", "Operação não permitida", HttpStatus.FORBIDDEN),
    NAO_ENCONTRADO("não-encontrado", "Não encontrado", HttpStatus.NOT_FOUND),
    CONFLITO("conflito", "Conflito", HttpStatus.CONFLICT),
    REGRA_DE_NEGOCIO("regra-de-negócio", "Regra de negócio", HttpStatus.UNPROCESSABLE_CONTENT),
    MUITAS_TENTATIVAS("muitas-tentativas", "Muitas tentativas", HttpStatus.TOO_MANY_REQUESTS),
    ERRO_INTERNO("erro-interno", "Erro interno", HttpStatus.INTERNAL_SERVER_ERROR);

    private static final String BASE = "https://minhagrana.dev/erros/";

    private final URI tipo;
    private final String titulo;
    private final HttpStatus status;

    TipoDeErro(String slug, String titulo, HttpStatus status) {
        this.tipo = URI.create(BASE + slug);
        this.titulo = titulo;
        this.status = status;
    }

    URI tipo() {
        return tipo;
    }

    String titulo() {
        return titulo;
    }

    HttpStatus status() {
        return status;
    }
}
