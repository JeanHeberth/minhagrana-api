package com.br.minhagranaapi.smoke.api;

import static io.restassured.RestAssured.given;

import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;

/** Rotas de operação, fora do prefixo /api/v1: health, Swagger UI e contrato gerado. */
public class OperacaoApi {

    private final RequestSpecification base;

    public OperacaoApi(RequestSpecification base) {
        this.base = base;
    }

    public Response health() {
        return given(base).accept("application/json").get("/actuator/health");
    }

    public Response swaggerUi() {
        return given(base).accept("text/html").get("/swagger-ui/index.html");
    }

    public Response apiDocs() {
        return given(base).accept("application/json").get("/v3/api-docs");
    }
}
