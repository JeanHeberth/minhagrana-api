package com.br.minhagranaapi.smoke.api;

import static io.restassured.RestAssured.given;

import io.restassured.http.ContentType;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;

/**
 * Chamadas genéricas sob /api/v1, usadas pelo smoke enquanto os recursos de negócio não têm objeto próprio.
 * Cada recurso novo (contas, categorias...) ganha sua classe aqui no pacote.
 */
public class ApiV1 {

    public static final String PREFIXO = "/api/v1";

    private final RequestSpecification base;

    public ApiV1(RequestSpecification base) {
        this.base = base;
    }

    public Response get(String caminho) {
        return given(base).accept(ContentType.JSON).get(PREFIXO + caminho);
    }

    public Response postJson(String caminho, String corpo) {
        return given(base).contentType(ContentType.JSON).accept(ContentType.JSON).body(corpo).post(PREFIXO + caminho);
    }
}
