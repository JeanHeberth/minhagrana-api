package com.br.minhagranaapi;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;
import org.bson.types.ObjectId;
import tools.jackson.databind.json.JsonMapper;

/** Cliente HTTP dos testes de integração: requisições à API e cadastro com login de uma pessoa nova. */
public final class ClienteDaApi {

    public static final String SENHA = "SenhaDeTeste123";

    private final HttpClient http = HttpClient.newHttpClient();
    private final JsonMapper json = new JsonMapper();
    private final int porta;

    public ClienteDaApi(int porta) {
        this.porta = porta;
    }

    public record Pessoa(ObjectId id, String access) {
    }

    public HttpResponse<String> requisicao(String metodo, String caminho, String token, String corpo)
            throws Exception {
        var construtor = HttpRequest.newBuilder(URI.create("http://localhost:" + porta + caminho))
                .method(metodo, corpo == null ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString(corpo));
        if (corpo != null) {
            construtor.header("Content-Type", "application/json");
        }
        if (token != null) {
            construtor.header("Authorization", "Bearer " + token);
        }
        return http.send(construtor.build(), HttpResponse.BodyHandlers.ofString());
    }

    public Pessoa cadastrarEEntrar() throws Exception {
        var email = UUID.randomUUID() + "@example.invalid";
        var cadastro = requisicao("POST", "/api/v1/auth/cadastro", null, """
                {"nome":"Pessoa de Teste","email":"%s","senha":"%s"}
                """.formatted(email, SENHA));
        assertThat(cadastro.statusCode()).isEqualTo(201);
        var id = new ObjectId(json.readTree(cadastro.body()).path("id").asString());
        var login = requisicao("POST", "/api/v1/auth/login", null, """
                {"email":"%s","senha":"%s"}
                """.formatted(email, SENHA));
        assertThat(login.statusCode()).isEqualTo(200);
        return new Pessoa(id, json.readTree(login.body()).path("accessToken").asString());
    }
}
