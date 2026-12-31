package com.br.minhagranaapi;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.bson.types.ObjectId;
import tools.jackson.databind.json.JsonMapper;

/** Cliente HTTP dos testes de integração: requisições à API e cadastro com login de uma pessoa nova. */
public final class ClienteDaApi {

    public static final String SENHA = "SenhaDeTeste123";

    private final JsonMapper json = new JsonMapper();
    private final HttpClient http;
    private final String base;

    public ClienteDaApi(int porta) {
        this(porta, "", HttpClient.newHttpClient());
    }

    /** Para a API publicada em um contexto ({@code /nome}) ou com um cliente que guarda cookies. */
    public ClienteDaApi(int porta, String contexto, HttpClient http) {
        this.base = "http://localhost:" + porta + contexto;
        this.http = http;
    }

    public record Pessoa(ObjectId id, String access) {
    }

    public HttpResponse<String> requisicao(String metodo, String caminho, String token, String corpo)
            throws Exception {
        var construtor = HttpRequest.newBuilder(URI.create(base + caminho))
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

    /** Id da categoria padrão (seção 5.4) com o nome e o tipo informados. */
    public String categoriaPadrao(Pessoa pessoa, String tipo, String nome) throws Exception {
        var resposta = requisicao("GET", "/api/v1/categorias?tipo=" + tipo, pessoa.access(), null);
        assertThat(resposta.statusCode()).isEqualTo(200);
        for (var categoria : json.readTree(resposta.body())) {
            if (categoria.path("nome").asString().equals(nome)) {
                return categoria.path("id").asString();
            }
        }
        throw new AssertionError("Categoria padrão " + nome + " não encontrada");
    }

    /** Campos da lista erros de um 400 de dados inválidos. */
    public List<String> camposComErro(HttpResponse<String> resposta) throws Exception {
        var problema = json.readTree(resposta.body());
        assertThat(problema.path("type").asString()).isEqualTo("https://minhagrana.dev/erros/dados-inválidos");
        var campos = new ArrayList<String>();
        problema.path("erros").forEach(erro -> campos.add(erro.path("campo").asString()));
        return campos;
    }

    /** Cria uma conta corrente e devolve o id. */
    public String criarConta(Pessoa pessoa, String nome, String saldoInicial) throws Exception {
        var resposta = requisicao("POST", "/api/v1/contas", pessoa.access(), """
                {"nome":"%s","tipo":"CORRENTE","saldoInicial":%s}
                """.formatted(nome, saldoInicial));
        assertThat(resposta.statusCode()).isEqualTo(201);
        return json.readTree(resposta.body()).path("id").asString();
    }
}
