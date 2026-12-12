package com.br.minhagranaapi;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.LinkedHashMap;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import org.assertj.core.api.SoftAssertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/** Cada exemplo de erro do /v3/api-docs é conferido contra a resposta real da API (MG-99). */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class ExemplosDeErroOpenApiIT {

    private static final String ID_DE_EXEMPLO = "665f1c2a9b1e8a3d4c5b6a71";
    private static final String OUTRO_ID = "665f1c2a9b1e8a3d4c5b6a72";

    private final HttpClient http = HttpClient.newHttpClient();
    private final JsonMapper json = new JsonMapper();

    @LocalServerPort
    private int porta;

    private record Chamada(String metodo, String caminho, String token, String corpo) {
    }

    @Test
    @DisplayName("MG-99 / TS-001, TS-002, TS-003 e TS-005 exemplos de erro iguais às respostas reais")
    void cadaExemploDeErroEIgualARespostaReal() throws Exception {
        var exemplos = exemplosDocumentados();
        var chamadas = chamadasQueProvocamCadaErro();

        assertThat(chamadas.keySet()).as("todo erro documentado tem um cenário real").isEqualTo(exemplos.keySet());

        var conferencias = new SoftAssertions();
        for (var cenario : chamadas.entrySet()) {
            var resposta = enviar(cenario.getValue());
            var status = cenario.getKey().substring(cenario.getKey().indexOf(' ') + 1);
            conferencias.assertThat(String.valueOf(resposta.statusCode())).as(cenario.getKey()).isEqualTo(status);
            conferencias.assertThat(resposta.headers().firstValue("Content-Type").orElse(""))
                    .as(cenario.getKey()).startsWith("application/problem+json");
            var corpo = (ObjectNode) json.readTree(resposta.body());
            corpo.put("instance", corpo.path("instance").asString().replaceAll("[0-9a-f]{24}", ID_DE_EXEMPLO));
            conferencias.assertThat((JsonNode) corpo).as(cenario.getKey()).isEqualTo(exemplos.get(cenario.getKey()));
        }
        conferencias.assertAll();
    }

    /** "operationId status" → exemplo publicado. */
    private TreeMap<String, JsonNode> exemplosDocumentados() throws Exception {
        var documento = json.readTree(enviar(new Chamada("GET", "/v3/api-docs", null, null)).body());
        var exemplos = new TreeMap<String, JsonNode>();
        for (var caminho : documento.path("paths")) {
            for (var operacao : caminho) {
                for (var resposta : operacao.path("responses").properties()) {
                    if (resposta.getKey().compareTo("400") >= 0) {
                        exemplos.put(operacao.path("operationId").asString() + " " + resposta.getKey(),
                                resposta.getValue().path("content").path("application/problem+json").path("example"));
                    }
                }
            }
        }
        return exemplos;
    }

    private LinkedHashMap<String, Chamada> chamadasQueProvocamCadaErro() throws Exception {
        var api = new ClienteDaApi(porta);
        var eu = api.cadastrarEEntrar();
        var token = eu.access();
        var chamadas = new LinkedHashMap<String, Chamada>();

        // Autenticação
        var email = UUID.randomUUID() + "@example.invalid";
        var cadastro = "{\"nome\":\"Pessoa de Teste\",\"email\":\"%s\",\"senha\":\"%s\"}"
                .formatted(email, ClienteDaApi.SENHA);
        assertThat(enviar(new Chamada("POST", "/api/v1/auth/cadastro", null, cadastro)).statusCode()).isEqualTo(201);
        var credenciaisErradas = "{\"email\":\"%s\",\"senha\":\"SenhaErrada123\"}".formatted(email);
        chamadas.put("cadastrar 400", post("/api/v1/auth/cadastro", null,
                "{\"email\":\"a@example.invalid\",\"senha\":\"SenhaDeTeste123\"}"));
        chamadas.put("cadastrar 409", post("/api/v1/auth/cadastro", null, cadastro));
        chamadas.put("login 400", post("/api/v1/auth/login", null, "{\"email\":\"a@example.invalid\",\"senha\":\"\"}"));
        chamadas.put("login 401", post("/api/v1/auth/login", null, credenciaisErradas));
        var bloqueado = "{\"email\":\"%s@example.invalid\",\"senha\":\"SenhaErrada123\"}".formatted(UUID.randomUUID());
        for (int tentativa = 0; tentativa < 5; tentativa++) {
            enviar(post("/api/v1/auth/login", null, bloqueado));
        }
        chamadas.put("login 429", post("/api/v1/auth/login", null, bloqueado));
        chamadas.put("renovarSessao 400", post("/api/v1/auth/refresh", null, "{"));
        chamadas.put("renovarSessao 401", post("/api/v1/auth/refresh", null, "{\"refreshToken\":\"invalido\"}"));
        chamadas.put("logout 400", post("/api/v1/auth/logout", null, "{"));
        chamadas.put("logout 401", post("/api/v1/auth/logout", null, "{\"refreshToken\":\"invalido\"}"));
        chamadas.put("recuperarSenha 400", post("/api/v1/auth/recuperar-senha", null, "{}"));
        chamadas.put("redefinirSenha 400", post("/api/v1/auth/redefinir-senha", null,
                "{\"token\":\"invalido\",\"novaSenha\":\"SenhaNova123\"}"));

        // Usuário
        var me = "/api/v1/usuarios/me";
        chamadas.put("consultarUsuario 401", new Chamada("GET", me, null, null));
        chamadas.put("atualizarUsuario 400", new Chamada("PUT", me, token, "{}"));
        chamadas.put("atualizarUsuario 401", new Chamada("PUT", me, null, "{\"nome\":\"Ana\"}"));
        chamadas.put("trocarSenha 400", new Chamada("PUT", me + "/senha", token,
                "{\"senhaAtual\":\"SenhaErrada123\",\"novaSenha\":\"SenhaNova123\"}"));
        chamadas.put("trocarSenha 401", new Chamada("PUT", me + "/senha", null, "{}"));
        chamadas.put("excluirUsuario 400", new Chamada("DELETE", me, token, "{\"senha\":\"SenhaErrada123\"}"));
        chamadas.put("excluirUsuario 401", new Chamada("DELETE", me, null, "{}"));

        // Contas
        var conta = api.criarConta(eu, "Carteira", "100.00");
        var outraConta = api.criarConta(eu, "Banco", "0");
        var contaRepetida = "{\"nome\":\"Banco\",\"tipo\":\"CORRENTE\",\"saldoInicial\":0}";
        var semNome = "{\"tipo\":\"CORRENTE\",\"saldoInicial\":0}";
        var inexistente = "/api/v1/contas/" + OUTRO_ID;
        chamadas.put("listarContas 401", new Chamada("GET", "/api/v1/contas", null, null));
        chamadas.put("criarConta 400", post("/api/v1/contas", token, semNome));
        chamadas.put("criarConta 401", post("/api/v1/contas", null, semNome));
        chamadas.put("criarConta 409", post("/api/v1/contas", token, contaRepetida));
        chamadas.put("detalharConta 401", new Chamada("GET", inexistente, null, null));
        chamadas.put("detalharConta 404", new Chamada("GET", inexistente, token, null));
        chamadas.put("editarConta 400", new Chamada("PUT", "/api/v1/contas/" + conta, token, semNome));
        chamadas.put("editarConta 401", new Chamada("PUT", inexistente, null, semNome));
        chamadas.put("editarConta 404", new Chamada("PUT", inexistente, token, semNome));
        chamadas.put("editarConta 409", new Chamada("PUT", "/api/v1/contas/" + conta, token, contaRepetida));
        chamadas.put("excluirConta 401", new Chamada("DELETE", inexistente, null, null));
        chamadas.put("excluirConta 404", new Chamada("DELETE", inexistente, token, null));
        chamadas.put("excluirConta 409", new Chamada("DELETE", "/api/v1/contas/" + conta, token, null));
        for (var acao : Set.of("arquivar", "desarquivar")) {
            chamadas.put(acao + "Conta 401", new Chamada("PATCH", inexistente + "/" + acao, null, null));
            chamadas.put(acao + "Conta 404", new Chamada("PATCH", inexistente + "/" + acao, token, null));
        }

        // Categorias
        var despesa = "{\"nome\":\"Pets\",\"tipo\":\"DESPESA\"}";
        var criada = enviar(post("/api/v1/categorias", token, despesa));
        assertThat(criada.statusCode()).isEqualTo(201);
        var categoria = json.readTree(criada.body()).path("id").asString();
        var repetida = "{\"nome\":\"Lazer\",\"tipo\":\"DESPESA\"}";
        var padrao = "/api/v1/categorias/" + api.categoriaPadrao(eu, "DESPESA", "Lazer");
        var semCategoria = "/api/v1/categorias/" + OUTRO_ID;
        chamadas.put("listarCategorias 401", new Chamada("GET", "/api/v1/categorias", null, null));
        chamadas.put("criarCategoria 400", post("/api/v1/categorias", token, "{\"tipo\":\"DESPESA\"}"));
        chamadas.put("criarCategoria 401", post("/api/v1/categorias", null, despesa));
        chamadas.put("criarCategoria 409", post("/api/v1/categorias", token, repetida));
        chamadas.put("editarCategoria 400",
                new Chamada("PUT", "/api/v1/categorias/" + categoria, token, "{\"tipo\":\"DESPESA\"}"));
        chamadas.put("editarCategoria 401", new Chamada("PUT", semCategoria, null, despesa));
        chamadas.put("editarCategoria 403", new Chamada("PUT", padrao, token, despesa));
        chamadas.put("editarCategoria 404", new Chamada("PUT", semCategoria, token, despesa));
        chamadas.put("editarCategoria 409", new Chamada("PUT", "/api/v1/categorias/" + categoria, token, repetida));
        chamadas.put("excluirCategoria 401", new Chamada("DELETE", semCategoria, null, null));
        chamadas.put("excluirCategoria 403", new Chamada("DELETE", padrao, token, null));
        chamadas.put("excluirCategoria 404", new Chamada("DELETE", semCategoria, token, null));
        chamadas.put("excluirCategoria 409", new Chamada("DELETE", "/api/v1/categorias/" + categoria, token, null));
        for (var acao : Set.of("desativar", "ativar")) {
            chamadas.put(acao + "Categoria 401", new Chamada("PATCH", semCategoria + "/" + acao, null, null));
            chamadas.put(acao + "Categoria 403", new Chamada("PATCH", padrao + "/" + acao, token, null));
            chamadas.put(acao + "Categoria 404", new Chamada("PATCH", semCategoria + "/" + acao, token, null));
        }

        // Lançamentos e transferências
        var lancamento = """
                {"tipo":"DESPESA","descricao":"Ração","valor":%s,"data":"2026-01-10","contaId":"%s","categoriaId":"%s"}
                """;
        var valido = lancamento.formatted("10", conta, categoria);
        var lancado = enviar(post("/api/v1/lancamentos", token, valido));
        assertThat(lancado.statusCode()).isEqualTo(201);
        var meuLancamento = "/api/v1/lancamentos/" + json.readTree(lancado.body()).path("id").asString();
        var salario = api.categoriaPadrao(eu, "RECEITA", "Salário");
        var transferencia = "{\"contaOrigemId\":\"%s\",\"contaDestinoId\":\"%s\",\"valor\":%s,\"data\":\"2026-01-10\"}";
        var transferida = enviar(post("/api/v1/transferencias", token,
                transferencia.formatted(conta, outraConta, "5")));
        assertThat(transferida.statusCode()).isEqualTo(201);
        var lado = "/api/v1/lancamentos/" + json.readTree(transferida.body()).path("saida").path("id").asString();
        var semLancamento = "/api/v1/lancamentos/" + OUTRO_ID;
        var valorZero = lancamento.formatted("0", conta, categoria);
        var tipoTrocado = lancamento.formatted("10", conta, salario);
        chamadas.put("listarLancamentos 400",
                new Chamada("GET", "/api/v1/lancamentos?inicio=2026-02-01&fim=2026-01-01", token, null));
        chamadas.put("listarLancamentos 401", new Chamada("GET", "/api/v1/lancamentos", null, null));
        chamadas.put("criarLancamento 400", post("/api/v1/lancamentos", token, valorZero));
        chamadas.put("criarLancamento 401", post("/api/v1/lancamentos", null, valido));
        chamadas.put("criarLancamento 404",
                post("/api/v1/lancamentos", token, lancamento.formatted("10", OUTRO_ID, categoria)));
        chamadas.put("criarLancamento 422", post("/api/v1/lancamentos", token, tipoTrocado));
        chamadas.put("detalharLancamento 401", new Chamada("GET", semLancamento, null, null));
        chamadas.put("detalharLancamento 404", new Chamada("GET", semLancamento, token, null));
        chamadas.put("editarLancamento 400", new Chamada("PUT", lado, token, valorZero));
        chamadas.put("editarLancamento 401", new Chamada("PUT", semLancamento, null, valido));
        chamadas.put("editarLancamento 404", new Chamada("PUT", semLancamento, token, valido));
        chamadas.put("editarLancamento 422", new Chamada("PUT", lado, token, valido));
        chamadas.put("excluirLancamento 400", new Chamada("DELETE", semLancamento + "?escopo=OUTRO", token, null));
        chamadas.put("excluirLancamento 401", new Chamada("DELETE", semLancamento, null, null));
        chamadas.put("excluirLancamento 404", new Chamada("DELETE", semLancamento, token, null));
        chamadas.put("pagarLancamento 400",
                new Chamada("PATCH", meuLancamento + "/pagar", token, "{\"data\":\"1999-01-01\"}"));
        chamadas.put("pagarLancamento 401", new Chamada("PATCH", semLancamento + "/pagar", null, null));
        chamadas.put("pagarLancamento 404", new Chamada("PATCH", semLancamento + "/pagar", token, null));
        chamadas.put("criarTransferencia 400",
                post("/api/v1/transferencias", token, transferencia.formatted(conta, outraConta, "0")));
        chamadas.put("criarTransferencia 401", post("/api/v1/transferencias", null, "{}"));
        chamadas.put("criarTransferencia 404",
                post("/api/v1/transferencias", token, transferencia.formatted(conta, OUTRO_ID, "5")));
        chamadas.put("criarTransferencia 422",
                post("/api/v1/transferencias", token, transferencia.formatted(conta, conta, "5")));
        var semTransferencia = "/api/v1/transferencias/" + OUTRO_ID;
        chamadas.put("excluirTransferencia 401", new Chamada("DELETE", semTransferencia, null, null));
        chamadas.put("excluirTransferencia 404", new Chamada("DELETE", semTransferencia, token, null));

        // Orçamentos
        var mercado = api.categoriaPadrao(eu, "DESPESA", "Mercado");
        var orcamento = "{\"categoriaId\":\"%s\",\"mes\":\"2027-01\",\"valorLimite\":%s}";
        var criadoOrcamento = enviar(post("/api/v1/orcamentos", token, orcamento.formatted(mercado, "100")));
        assertThat(criadoOrcamento.statusCode()).isEqualTo(201);
        var meuOrcamento = "/api/v1/orcamentos/" + json.readTree(criadoOrcamento.body()).path("id").asString();
        var semOrcamento = "/api/v1/orcamentos/" + OUTRO_ID;
        chamadas.put("listarOrcamentos 400", new Chamada("GET", "/api/v1/orcamentos?mes=2027-13", token, null));
        chamadas.put("listarOrcamentos 401", new Chamada("GET", "/api/v1/orcamentos", null, null));
        chamadas.put("criarOrcamento 400", post("/api/v1/orcamentos", token, orcamento.formatted(mercado, "0")));
        chamadas.put("criarOrcamento 401", post("/api/v1/orcamentos", null, orcamento.formatted(mercado, "100")));
        chamadas.put("criarOrcamento 404", post("/api/v1/orcamentos", token, orcamento.formatted(OUTRO_ID, "100")));
        chamadas.put("criarOrcamento 409", post("/api/v1/orcamentos", token, orcamento.formatted(mercado, "100")));
        chamadas.put("criarOrcamento 422", post("/api/v1/orcamentos", token, orcamento.formatted(salario, "100")));
        chamadas.put("copiarOrcamentos 400", post("/api/v1/orcamentos/copiar?de=2027-01&para=2027-01", token, null));
        chamadas.put("copiarOrcamentos 401", post("/api/v1/orcamentos/copiar?de=2027-01&para=2027-02", null, null));
        chamadas.put("editarOrcamento 400", new Chamada("PUT", meuOrcamento, token, "{\"valorLimite\":0}"));
        chamadas.put("editarOrcamento 401", new Chamada("PUT", semOrcamento, null, "{\"valorLimite\":10}"));
        chamadas.put("editarOrcamento 404", new Chamada("PUT", semOrcamento, token, "{\"valorLimite\":10}"));
        chamadas.put("excluirOrcamento 401", new Chamada("DELETE", semOrcamento, null, null));
        chamadas.put("excluirOrcamento 404", new Chamada("DELETE", semOrcamento, token, null));
        chamadas.put("dashboard 400", new Chamada("GET", "/api/v1/dashboard?mes=2027-13", token, null));
        chamadas.put("dashboard 401", new Chamada("GET", "/api/v1/dashboard", null, null));
        chamadas.put("relatorioCategorias 400",
                new Chamada("GET", "/api/v1/relatorios/categorias?inicio=2026-02-01&fim=2026-01-01", token, null));
        chamadas.put("relatorioCategorias 401", new Chamada("GET", "/api/v1/relatorios/categorias", null, null));
        chamadas.put("relatorioEvolucao 400", new Chamada("GET", "/api/v1/relatorios/evolucao?meses=7", token, null));
        chamadas.put("relatorioEvolucao 401", new Chamada("GET", "/api/v1/relatorios/evolucao", null, null));
        chamadas.put("exportarCsv 400",
                new Chamada("GET", "/api/v1/relatorios/lancamentos.csv?inicio=2026-02-01&fim=2026-01-01", token, null));
        chamadas.put("exportarCsv 401", new Chamada("GET", "/api/v1/relatorios/lancamentos.csv", null, null));
        return chamadas;
    }

    private static Chamada post(String caminho, String token, String corpo) {
        return new Chamada("POST", caminho, token, corpo);
    }

    /** Pede pt-BR para que as mensagens padrão do Bean Validation não dependam do idioma da máquina. */
    private HttpResponse<String> enviar(Chamada chamada) throws Exception {
        var construtor = HttpRequest.newBuilder(URI.create("http://localhost:" + porta + chamada.caminho()))
                .header("Accept-Language", "pt-BR")
                .method(chamada.metodo(), chamada.corpo() == null ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString(chamada.corpo()));
        if (chamada.corpo() != null) {
            construtor.header("Content-Type", "application/json");
        }
        if (chamada.token() != null) {
            construtor.header("Authorization", "Bearer " + chamada.token());
        }
        return http.send(construtor.build(), HttpResponse.BodyHandlers.ofString());
    }
}
