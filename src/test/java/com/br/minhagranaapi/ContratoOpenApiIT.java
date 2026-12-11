package com.br.minhagranaapi;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import org.junit.jupiter.api.DisplayName;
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

    /** Mesmos status de erro, media type e schema do contrato, em toda operação implementada (MG-99). */
    @Test
    @DisplayName("MG-99 / TS-004 respostas de erro iguais às do contrato")
    void respostasDeErroSeguemOContrato() throws Exception {
        var contrato = lerYaml(Files.readString(Path.of("minhagrana-openapi.yaml")));
        var gerado = lerYaml(buscarOpenApiGerado());

        assertThat(erros(gerado, gerado, PREFIXO_DA_API))
                .isNotEmpty()
                .allSatisfy((operacao, respostas) ->
                        assertThat(respostas).as(operacao).isEqualTo(erros(contrato, contrato, "").get(operacao)));
        for (var schema : new String[] {"Problema", "CampoErro"}) {
            var esperado = em(contrato, "components", "schemas", schema);
            var obtido = em(gerado, "components", "schemas", schema);
            assertThat(obtido).as(schema).isNotNull();
            assertThat(Set.copyOf((List<?>) obtido.get("required")))
                    .isEqualTo(Set.copyOf((List<?>) esperado.get("required")));
            assertThat(em(obtido, "properties").keySet()).isEqualTo(em(esperado, "properties").keySet());
        }
    }

    /** "MÉTODO /caminho" → status de erro → media type → schema referenciado. */
    private static Map<String, Map<String, Map<String, Object>>> erros(Map<String, Object> documento,
            Map<String, Object> raiz, String prefixo) {
        var resultado = new TreeMap<String, Map<String, Map<String, Object>>>();
        em(documento, "paths").forEach((caminho, item) -> comoMapa(item).forEach((metodo, operacao) -> {
            if (!METODOS_HTTP.contains(metodo)) {
                return;
            }
            var respostas = new TreeMap<String, Map<String, Object>>();
            em(comoMapa(operacao), "responses").forEach((status, resposta) -> {
                if (String.valueOf(status).compareTo("400") < 0) {
                    return;
                }
                var definicao = comoMapa(resposta);
                if (definicao.get("$ref") instanceof String ref) {
                    definicao = em(raiz, ref.substring(2).split("/"));
                }
                var conteudo = new TreeMap<String, Object>();
                var media = em(definicao, "content");
                if (media != null) {
                    media.forEach((tipo, corpo) -> conteudo.put(tipo, em(comoMapa(corpo), "schema").get("$ref")));
                }
                respostas.put(String.valueOf(status), conteudo);
            });
            resultado.put(metodo.toUpperCase() + " " + normalizar(caminho, prefixo), respostas);
        }));
        return resultado;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> comoMapa(Object valor) {
        return (Map<String, Object>) valor;
    }

    private static Map<String, Object> em(Map<String, Object> documento, String... chaves) {
        var atual = documento;
        for (var chave : chaves) {
            atual = atual == null ? null : comoMapa(atual.get(chave));
        }
        return atual;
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
