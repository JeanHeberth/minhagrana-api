package com.br.minhagranaapi;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.yaml.snakeyaml.Yaml;

/**
 * Compara o OpenAPI gerado pela aplicação com o contrato design first (minhagrana-openapi.yaml), conforme o MG-31.
 *
 * <p>A comparação vai num sentido só: toda operação implementada precisa estar no contrato. O contrato pode ter
 * operações ainda não implementadas, porque é escrito antes do código.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class ContratoOpenApiIT {

    private static final String PREFIXO_DA_API = "/api/v1";
    private static final Set<String> METODOS_HTTP =
            Set.of("get", "put", "post", "delete", "options", "head", "patch", "trace");

    @LocalServerPort
    private int porta;

    @Test
    void todaOperacaoImplementadaEstaNoContrato() throws Exception {
        var contrato = operacoes(lerYaml(Files.readString(Path.of("minhagrana-openapi.yaml"))), "");
        var gerado = operacoes(lerYaml(buscarOpenApiGerado()), PREFIXO_DA_API);

        assertThat(gerado).as("operações geradas pela aplicação").isNotEmpty();
        assertThat(contrato)
                .as("operações implementadas que faltam em minhagrana-openapi.yaml")
                .containsAll(gerado);
    }

    private String buscarOpenApiGerado() throws Exception {
        var requisicao = HttpRequest.newBuilder(URI.create("http://localhost:" + porta + "/v3/api-docs"))
                .GET()
                .build();
        var resposta = HttpClient.newHttpClient().send(requisicao, HttpResponse.BodyHandlers.ofString());
        assertThat(resposta.statusCode()).isEqualTo(200);
        return resposta.body();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> lerYaml(String conteudo) {
        // JSON também é YAML válido, então o mesmo leitor serve para o contrato e para o /v3/api-docs.
        return new Yaml().load(conteudo);
    }

    /** Operações no formato "MÉTODO /caminho", com o prefixo removido e os parâmetros de caminho anonimizados. */
    @SuppressWarnings("unchecked")
    private static Set<String> operacoes(Map<String, Object> documento, String prefixo) {
        var resultado = new TreeSet<String>();
        var caminhos = (Map<String, Map<String, Object>>) documento.getOrDefault("paths", Map.of());
        caminhos.forEach((caminho, item) -> item.keySet().stream()
                .filter(METODOS_HTTP::contains)
                .forEach(metodo -> resultado.add(metodo.toUpperCase() + " " + normalizar(caminho, prefixo))));
        return resultado;
    }

    private static String normalizar(String caminho, String prefixo) {
        var semPrefixo = !prefixo.isEmpty() && caminho.startsWith(prefixo)
                ? caminho.substring(prefixo.length())
                : caminho;
        return semPrefixo.replaceAll("\\{[^}]+}", "{}");
    }
}
