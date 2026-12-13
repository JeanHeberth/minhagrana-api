package com.br.minhagranaapi.categoria;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.data.mongodb.core.query.Query.query;

import com.br.minhagranaapi.ClienteDaApi;
import com.br.minhagranaapi.ClienteDaApi.Pessoa;
import com.br.minhagranaapi.TestcontainersConfiguration;
import java.math.BigDecimal;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.bson.Document;
import org.bson.types.Decimal128;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** HU-09 Gerenciar categorias (MG-53). Os nomes citam os cenários do card de teste MG-54. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class CategoriaIT {

    private static final String CATEGORIAS = "/api/v1/categorias";
    private static final List<String> DESPESAS_PADRAO = List.of("Alimentação", "Mercado", "Moradia", "Transporte",
            "Saúde", "Educação", "Lazer", "Compras", "Assinaturas", "Contas e serviços", "Impostos e taxas", "Outros");
    private static final List<String> RECEITAS_PADRAO = List.of("Salário", "Freelance", "Investimentos", "Presente",
            "Reembolso", "Outros");
    private static final String PETS = """
            {"nome":"  Pets ","tipo":"DESPESA","icone":"pets","cor":"#2E7D32"}
            """;

    private final JsonMapper json = new JsonMapper();

    @LocalServerPort
    private int porta;

    @Autowired
    private MongoTemplate mongo;

    @Test
    @DisplayName("MG-53 / TS-001 usuário novo vê as categorias padrão da seção 5.4")
    void usuarioNovoVeAsCategoriasPadrao() throws Exception {
        var pessoa = cadastrarEEntrar();

        var todas = lista(requisicao("GET", CATEGORIAS, pessoa.access(), null));
        assertThat(todas.size()).isEqualTo(18);
        todas.forEach(categoria -> {
            assertThat(categoria.path("padrao").asBoolean()).isTrue();
            assertThat(categoria.path("ativa").asBoolean()).isTrue();
            assertThat(categoria.path("id").asString()).matches("^[0-9a-f]{24}$");
            assertThat(categoria.has("usuarioId")).isFalse();
        });

        assertThat(nomes(requisicao("GET", CATEGORIAS + "?tipo=DESPESA", pessoa.access(), null)))
                .containsExactlyInAnyOrderElementsOf(DESPESAS_PADRAO);
        assertThat(nomes(requisicao("GET", CATEGORIAS + "?tipo=RECEITA&ativas=true", pessoa.access(), null)))
                .containsExactlyInAnyOrderElementsOf(RECEITAS_PADRAO);
    }

    @Test
    @DisplayName("MG-135 CA1, CA2 e CA4 categorias padrão retornam o ícone e a cor da tabela D1")
    void categoriasPadraoRetornamIconeECorDaTabelaD1() throws Exception {
        var pessoa = cadastrarEEntrar();
        var esperado = Map.ofEntries(
                Map.entry("DESPESA|Alimentação", "restaurant|#E65100"),
                Map.entry("DESPESA|Mercado", "shopping_cart|#D98A00"),
                Map.entry("DESPESA|Moradia", "home|#6D4C41"),
                Map.entry("DESPESA|Transporte", "directions_car|#1565C0"),
                Map.entry("DESPESA|Saúde", "health_and_safety|#00838F"),
                Map.entry("DESPESA|Educação", "school|#5E35B1"),
                Map.entry("DESPESA|Lazer", "sports_esports|#AD1457"),
                Map.entry("DESPESA|Compras", "shopping_bag|#37474F"),
                Map.entry("DESPESA|Assinaturas", "subscriptions|#3949AB"),
                Map.entry("DESPESA|Contas e serviços", "receipt_long|#0277BD"),
                Map.entry("DESPESA|Impostos e taxas", "account_balance|#827717"),
                Map.entry("DESPESA|Outros", "more_horiz|#757575"),
                Map.entry("RECEITA|Salário", "payments|#00695C"),
                Map.entry("RECEITA|Freelance", "work|#0097A7"),
                Map.entry("RECEITA|Investimentos", "trending_up|#33691E"),
                Map.entry("RECEITA|Presente", "redeem|#C2185B"),
                Map.entry("RECEITA|Reembolso", "assignment_return|#6A1B9A"),
                Map.entry("RECEITA|Outros", "more_horiz|#757575"));

        var obtido = new java.util.HashMap<String, String>();
        lista(requisicao("GET", CATEGORIAS, pessoa.access(), null)).forEach(categoria -> obtido.put(
                categoria.path("tipo").asString() + "|" + categoria.path("nome").asString(),
                categoria.path("icone").asString() + "|" + categoria.path("cor").asString()));

        assertThat(obtido).isEqualTo(esperado);
    }

    @Test
    @DisplayName("MG-135 CA5 cor fora de #RRGGBB responde 400 em cor; maiúscula e minúscula são aceitas como enviadas")
    void corForaDoFormatoResponde400() throws Exception {
        var pessoa = cadastrarEEntrar();
        for (var cor : List.of("verde", "#FFF", "#GGGGGG", "", "123456", "#1234567")) {
            campoInvalido(pessoa, "POST", CATEGORIAS,
                    "{\"nome\":\"A\",\"tipo\":\"DESPESA\",\"cor\":\"" + cor + "\"}", "cor");
        }
        var minuscula = requisicao("POST", CATEGORIAS, pessoa.access(),
                "{\"nome\":\"A\",\"tipo\":\"DESPESA\",\"cor\":\"#abcdef\"}");
        assertThat(minuscula.statusCode()).isEqualTo(201);
        assertThat(json.readTree(minuscula.body()).path("cor").asString()).isEqualTo("#abcdef");
    }

    @Test
    @DisplayName("MG-135 CA6 e D3 criação sem cor e ícone grava os padrões; PUT sem os campos mantém os valores")
    void semCorEIconeGravaPadraoEPutAusenteMantem() throws Exception {
        var pessoa = cadastrarEEntrar();

        var criacao = requisicao("POST", CATEGORIAS, pessoa.access(), "{\"nome\":\"Viagem\",\"tipo\":\"DESPESA\"}");

        assertThat(criacao.statusCode()).isEqualTo(201);
        var criada = json.readTree(criacao.body());
        assertThat(criada.path("cor").asString()).isEqualTo("#9E9E9E");
        assertThat(criada.path("icone").asString()).isEqualTo("category");

        var pets = json.readTree(requisicao("POST", CATEGORIAS, pessoa.access(), PETS).body()).path("id").asString();
        var edicao = requisicao("PUT", CATEGORIAS + "/" + pets, pessoa.access(),
                "{\"nome\":\"Pets\",\"tipo\":\"DESPESA\"}");
        assertThat(edicao.statusCode()).isEqualTo(200);
        var editada = json.readTree(edicao.body());
        assertThat(editada.path("icone").asString()).isEqualTo("pets");
        assertThat(editada.path("cor").asString()).isEqualTo("#2E7D32");
    }

    @Test
    @DisplayName("MG-53 / TS-002 categoria padrão responde 403 ao editar, excluir, desativar e ativar (RN08)")
    void categoriaPadraoResponde403() throws Exception {
        var pessoa = cadastrarEEntrar();
        var mercado = idPorNome(pessoa, "DESPESA", "Mercado");
        var caminho = CATEGORIAS + "/" + mercado;

        var respostas = List.of(
                requisicao("PUT", caminho, pessoa.access(), "{\"nome\":\"Feira\",\"tipo\":\"DESPESA\"}"),
                requisicao("PUT", caminho, pessoa.access(), "{\"nome\":\"\"}"),
                requisicao("DELETE", caminho, pessoa.access(), null),
                requisicao("PATCH", caminho + "/desativar", pessoa.access(), null),
                requisicao("PATCH", caminho + "/ativar", pessoa.access(), null));
        for (var resposta : respostas) {
            assertThat(resposta.statusCode()).as(resposta.request().method() + " " + resposta.request().uri())
                    .isEqualTo(403);
            var problema = json.readTree(resposta.body());
            assertThat(problema.path("type").asString()).isEqualTo("https://minhagrana.dev/erros/operação-não-permitida");
            assertThat(problema.path("detail").asString()).isEqualTo("Categorias padrão não podem ser alteradas.");
        }
        var padrao = mongo.findOne(query(Criteria.where("_id").is(new ObjectId(mercado))), Document.class, "categorias");
        assertThat(padrao.getString("nome")).isEqualTo("Mercado");
        assertThat(padrao.getBoolean("ativa")).isTrue();
    }

    @Test
    @DisplayName("MG-53 / TS-003 e TS-006 cria personalizada; nome repetido ou de padrão no mesmo tipo responde 409")
    void criaPersonalizadaENomeRepetidoResponde409() throws Exception {
        var pessoa = cadastrarEEntrar();
        var outra = cadastrarEEntrar();

        var criacao = requisicao("POST", CATEGORIAS, pessoa.access(), PETS);

        assertThat(criacao.statusCode()).isEqualTo(201);
        var criada = json.readTree(criacao.body());
        var id = criada.path("id").asString();
        assertThat(criacao.headers().firstValue("Location")).hasValueSatisfying(
                local -> assertThat(local).endsWith(CATEGORIAS + "/" + id));
        assertThat(criada.path("nome").asString()).isEqualTo("Pets");
        assertThat(criada.path("tipo").asString()).isEqualTo("DESPESA");
        assertThat(criada.path("icone").asString()).isEqualTo("pets");
        assertThat(criada.path("cor").asString()).isEqualTo("#2E7D32");
        assertThat(criada.path("padrao").asBoolean()).isFalse();
        assertThat(criada.path("ativa").asBoolean()).isTrue();
        var gravada = mongo.findOne(query(Criteria.where("_id").is(new ObjectId(id))), Document.class, "categorias");
        assertThat(gravada.get("usuarioId")).isEqualTo(pessoa.id());
        assertThat(nomes(requisicao("GET", CATEGORIAS + "?tipo=DESPESA", pessoa.access(), null))).contains("Pets");

        var repetida = requisicao("POST", CATEGORIAS, pessoa.access(), PETS);
        assertThat(repetida.statusCode()).isEqualTo(409);
        assertThat(json.readTree(repetida.body()).path("detail").asString())
                .isEqualTo("Já existe uma categoria com este nome neste tipo.");
        assertThat(requisicao("POST", CATEGORIAS, pessoa.access(), "{\"nome\":\"Mercado\",\"tipo\":\"DESPESA\"}")
                .statusCode()).isEqualTo(409);
        assertThat(requisicao("POST", CATEGORIAS, pessoa.access(), "{\"nome\":\"Mercado\",\"tipo\":\"RECEITA\"}")
                .statusCode()).isEqualTo(201);

        assertThat(requisicao("POST", CATEGORIAS, pessoa.access(), "{\"nome\":\"Pets\",\"tipo\":\"RECEITA\"}")
                .statusCode()).isEqualTo(201);
        assertThat(requisicao("POST", CATEGORIAS, outra.access(), PETS).statusCode()).isEqualTo(201);
        assertThat(nomes(requisicao("GET", CATEGORIAS + "?tipo=DESPESA", outra.access(), null)))
                .containsOnlyOnce("Pets");
    }

    @Test
    @DisplayName("MG-53 / TS-003, TS-006 e TS-008 edita a personalizada; sem lançamentos pode trocar o tipo")
    void editaPersonalizada() throws Exception {
        var pessoa = cadastrarEEntrar();
        var pets = criar(pessoa, "Pets", "DESPESA");
        criar(pessoa, "Viagem", "DESPESA");

        var resposta = requisicao("PUT", CATEGORIAS + "/" + pets, pessoa.access(), """
                {"nome":" Pet shop ","tipo":"DESPESA","cor":"#000000"}
                """);

        assertThat(resposta.statusCode()).isEqualTo(200);
        var editada = json.readTree(resposta.body());
        assertThat(editada.path("id").asString()).isEqualTo(pets);
        assertThat(editada.path("nome").asString()).isEqualTo("Pet shop");
        assertThat(editada.path("cor").asString()).isEqualTo("#000000");
        assertThat(editada.path("icone").asString()).isEqualTo("category");
        assertThat(editada.path("padrao").asBoolean()).isFalse();

        assertThat(requisicao("PUT", CATEGORIAS + "/" + pets, pessoa.access(),
                "{\"nome\":\"Viagem\",\"tipo\":\"DESPESA\"}").statusCode()).isEqualTo(409);
        assertThat(requisicao("PUT", CATEGORIAS + "/" + pets, pessoa.access(),
                "{\"nome\":\"Lazer\",\"tipo\":\"DESPESA\"}").statusCode()).isEqualTo(409);
        var trocaDeTipo = requisicao("PUT", CATEGORIAS + "/" + pets, pessoa.access(),
                "{\"nome\":\"Pet shop\",\"tipo\":\"RECEITA\"}");
        assertThat(trocaDeTipo.statusCode()).isEqualTo(200);
        assertThat(json.readTree(trocaDeTipo.body()).path("tipo").asString()).isEqualTo("RECEITA");
    }

    @Test
    @DisplayName("MG-53 / TS-004, TS-007 e TS-008 com lançamentos não é excluída nem muda de tipo e pode ser desativada")
    void personalizadaComLancamentosSoPodeSerDesativada() throws Exception {
        var pessoa = cadastrarEEntrar();
        var pets = criar(pessoa, "Pets", "DESPESA");
        lancar(pessoa, pets);

        var exclusao = requisicao("DELETE", CATEGORIAS + "/" + pets, pessoa.access(), null);
        assertThat(exclusao.statusCode()).isEqualTo(409);
        assertThat(json.readTree(exclusao.body()).path("detail").asString())
                .isEqualTo("A categoria tem lançamentos e só pode ser desativada.");
        var trocaDeTipo = requisicao("PUT", CATEGORIAS + "/" + pets, pessoa.access(),
                "{\"nome\":\"Pets\",\"tipo\":\"RECEITA\"}");
        assertThat(trocaDeTipo.statusCode()).isEqualTo(409);
        assertThat(json.readTree(trocaDeTipo.body()).path("detail").asString())
                .isEqualTo("A categoria tem lançamentos e não pode mudar de tipo.");
        assertThat(nomes(requisicao("GET", CATEGORIAS + "?tipo=DESPESA", pessoa.access(), null))).contains("Pets");

        assertThat(requisicao("PATCH", CATEGORIAS + "/" + pets + "/desativar", pessoa.access(), null).statusCode())
                .isEqualTo(204);
        assertThat(nomes(requisicao("GET", CATEGORIAS + "?ativas=true", pessoa.access(), null))).doesNotContain("Pets");
        assertThat(nomes(requisicao("GET", CATEGORIAS, pessoa.access(), null))).doesNotContain("Pets");
        var comInativas = lista(requisicao("GET", CATEGORIAS + "?ativas=false&tipo=DESPESA", pessoa.access(), null));
        assertThat(comInativas.size()).isEqualTo(13);
        assertThat(porNome(comInativas, "Pets").path("ativa").asBoolean()).isFalse();

        assertThat(requisicao("PATCH", CATEGORIAS + "/" + pets + "/ativar", pessoa.access(), null).statusCode())
                .isEqualTo(204);
        assertThat(nomes(requisicao("GET", CATEGORIAS, pessoa.access(), null))).contains("Pets");
    }

    @Test
    @DisplayName("MG-53 / TS-004 personalizada sem lançamentos é excluída")
    void excluiPersonalizadaSemLancamentos() throws Exception {
        var pessoa = cadastrarEEntrar();
        var viagem = criar(pessoa, "Viagem", "DESPESA");

        assertThat(requisicao("DELETE", CATEGORIAS + "/" + viagem, pessoa.access(), null).statusCode()).isEqualTo(204);
        assertThat(nomes(requisicao("GET", CATEGORIAS + "?ativas=false", pessoa.access(), null))).doesNotContain("Viagem");
        assertThat(requisicao("DELETE", CATEGORIAS + "/" + viagem, pessoa.access(), null).statusCode()).isEqualTo(404);
    }

    @Test
    @DisplayName("MG-53 / TS-005 categoria de outro usuário responde 404 (RN05)")
    void categoriaDeOutroUsuarioResponde404() throws Exception {
        var dona = cadastrarEEntrar();
        var intrusa = cadastrarEEntrar();
        var pets = criar(dona, "Pets", "DESPESA");
        var caminho = CATEGORIAS + "/" + pets;

        var respostas = new ArrayList<HttpResponse<String>>();
        respostas.add(requisicao("PUT", caminho, intrusa.access(), "{\"nome\":\"Invadida\",\"tipo\":\"DESPESA\"}"));
        respostas.add(requisicao("PUT", caminho, intrusa.access(), "{\"nome\":\"\"}"));
        respostas.add(requisicao("DELETE", caminho, intrusa.access(), null));
        respostas.add(requisicao("PATCH", caminho + "/desativar", intrusa.access(), null));
        respostas.add(requisicao("PATCH", caminho + "/ativar", intrusa.access(), null));
        respostas.add(requisicao("PUT", CATEGORIAS + "/nao-e-um-id", intrusa.access(), "{\"nome\":\"A\",\"tipo\":\"DESPESA\"}"));
        respostas.add(requisicao("DELETE", CATEGORIAS + "/nao-e-um-id", intrusa.access(), null));
        respostas.add(requisicao("PATCH", CATEGORIAS + "/" + new ObjectId().toHexString() + "/desativar",
                intrusa.access(), null));
        for (var resposta : respostas) {
            assertThat(resposta.statusCode()).as(resposta.request().method() + " " + resposta.request().uri())
                    .isEqualTo(404);
            assertThat(json.readTree(resposta.body()).path("type").asString())
                    .isEqualTo("https://minhagrana.dev/erros/não-encontrado");
        }
        assertThat(nomes(requisicao("GET", CATEGORIAS + "?ativas=false", intrusa.access(), null))).doesNotContain("Pets");
        assertThat(porNome(lista(requisicao("GET", CATEGORIAS, dona.access(), null)), "Pets").path("ativa").asBoolean())
                .isTrue();
    }

    @Test
    @DisplayName("MG-53 / TS-009 payload inválido responde 400 indicando o campo, inclusive o ícone")
    void payloadInvalidoIndicaOCampo() throws Exception {
        var pessoa = cadastrarEEntrar();
        var pets = criar(pessoa, "Pets", "DESPESA");

        campoInvalido(pessoa, "POST", CATEGORIAS, "{\"tipo\":\"DESPESA\"}", "nome");
        campoInvalido(pessoa, "POST", CATEGORIAS, "{\"nome\":\"  \",\"tipo\":\"DESPESA\"}", "nome");
        campoInvalido(pessoa, "POST", CATEGORIAS, "{\"nome\":\"" + "a".repeat(41) + "\",\"tipo\":\"DESPESA\"}", "nome");
        campoInvalido(pessoa, "POST", CATEGORIAS, "{\"nome\":\"A\"}", "tipo");
        campoInvalido(pessoa, "POST", CATEGORIAS, "{\"nome\":\"A\",\"tipo\":\"TRANSFERENCIA_SAIDA\"}", "tipo");
        campoInvalido(pessoa, "POST", CATEGORIAS, "{\"nome\":\"A\",\"tipo\":\"DESPESA\",\"cor\":\"azul\"}", "cor");
        for (var icone : List.of("i".repeat(41), "Shopping-Cart", "shopping cart", "SHOPPING_CART", "carrinho-1", "")) {
            campoInvalido(pessoa, "POST", CATEGORIAS,
                    "{\"nome\":\"A\",\"tipo\":\"DESPESA\",\"icone\":\"" + icone + "\"}", "icone");
        }
        campoInvalido(pessoa, "PUT", CATEGORIAS + "/" + pets,
                "{\"nome\":\"Pets\",\"tipo\":\"DESPESA\",\"icone\":\"Shopping-Cart\"}", "icone");
        campoInvalido(pessoa, "PUT", CATEGORIAS + "/" + pets, "{\"nome\":\"\",\"tipo\":\"DESPESA\"}", "nome");
        assertThat(requisicao("GET", CATEGORIAS + "?tipo=OUTRO", pessoa.access(), null).statusCode()).isEqualTo(400);

        var limite = requisicao("POST", CATEGORIAS, pessoa.access(),
                "{\"nome\":\"" + "b".repeat(40) + "\",\"tipo\":\"RECEITA\",\"icone\":\"" + "i".repeat(40) + "\"}");
        assertThat(limite.statusCode()).isEqualTo(201);
        var materialSymbols = requisicao("POST", CATEGORIAS, pessoa.access(),
                "{\"nome\":\"Mercado 2\",\"tipo\":\"DESPESA\",\"icone\":\"shopping_cart_2\"}");
        assertThat(materialSymbols.statusCode()).isEqualTo(201);
        assertThat(json.readTree(materialSymbols.body()).path("icone").asString()).isEqualTo("shopping_cart_2");
        assertThat(requisicao("PUT", CATEGORIAS + "/" + pets, pessoa.access(),
                "{\"nome\":\"Pets\",\"tipo\":\"DESPESA\",\"icone\":\"pets\"}").statusCode()).isEqualTo(200);
    }

    @Test
    @DisplayName("MG-53 sem token ou com token inválido responde 401 em todas as operações")
    void exigeBearerEmTodasAsOperacoes() throws Exception {
        var id = new ObjectId().toHexString();
        var corpo = "{\"nome\":\"A\",\"tipo\":\"DESPESA\"}";
        for (var token : new String[] {null, "token-invalido"}) {
            assertThat(requisicao("GET", CATEGORIAS, token, null).statusCode()).isEqualTo(401);
            assertThat(requisicao("POST", CATEGORIAS, token, corpo).statusCode()).isEqualTo(401);
            assertThat(requisicao("PUT", CATEGORIAS + "/" + id, token, corpo).statusCode()).isEqualTo(401);
            assertThat(requisicao("DELETE", CATEGORIAS + "/" + id, token, null).statusCode()).isEqualTo(401);
            assertThat(requisicao("PATCH", CATEGORIAS + "/" + id + "/desativar", token, null).statusCode()).isEqualTo(401);
            assertThat(requisicao("PATCH", CATEGORIAS + "/" + id + "/ativar", token, null).statusCode()).isEqualTo(401);
        }
    }

    @Test
    @DisplayName("MG-53 Swagger publica as operações de categorias com os ids do contrato")
    void swaggerPublicaOperacoesDeCategorias() throws Exception {
        var caminhos = json.readTree(requisicao("GET", "/v3/api-docs", null, null).body()).path("paths");

        assertThat(caminhos.path(CATEGORIAS).path("get").path("operationId").asString()).isEqualTo("listarCategorias");
        assertThat(caminhos.path(CATEGORIAS).path("post").path("operationId").asString()).isEqualTo("criarCategoria");
        assertThat(caminhos.path(CATEGORIAS + "/{id}").path("put").path("operationId").asString())
                .isEqualTo("editarCategoria");
        assertThat(caminhos.path(CATEGORIAS + "/{id}").path("delete").path("operationId").asString())
                .isEqualTo("excluirCategoria");
        assertThat(caminhos.path(CATEGORIAS + "/{id}/desativar").path("patch").path("operationId").asString())
                .isEqualTo("desativarCategoria");
        assertThat(caminhos.path(CATEGORIAS + "/{id}/ativar").path("patch").path("operationId").asString())
                .isEqualTo("ativarCategoria");
        assertThat(caminhos.path(CATEGORIAS).path("get").path("security").path(0).has("bearerAuth")).isTrue();
    }

    private void campoInvalido(Pessoa pessoa, String metodo, String caminho, String corpo, String campo)
            throws Exception {
        var resposta = requisicao(metodo, caminho, pessoa.access(), corpo);
        assertThat(resposta.statusCode()).as(corpo).isEqualTo(400);
        var problema = json.readTree(resposta.body());
        assertThat(problema.path("type").asString()).isEqualTo("https://minhagrana.dev/erros/dados-inválidos");
        var campos = new ArrayList<String>();
        problema.path("erros").forEach(erro -> campos.add(erro.path("campo").asString()));
        assertThat(campos).as(corpo).contains(campo);
    }

    private String criar(Pessoa pessoa, String nome, String tipo) throws Exception {
        var resposta = requisicao("POST", CATEGORIAS, pessoa.access(), """
                {"nome":"%s","tipo":"%s"}
                """.formatted(nome, tipo));
        assertThat(resposta.statusCode()).isEqualTo(201);
        return json.readTree(resposta.body()).path("id").asString();
    }

    /** Grava o lançamento direto no banco, no formato da seção 5.2, até existir a API de lançamentos (MG-57). */
    private void lancar(Pessoa pessoa, String categoria) {
        mongo.insert(new Document("usuarioId", pessoa.id()).append("contaId", new ObjectId())
                .append("categoriaId", new ObjectId(categoria)).append("tipo", "DESPESA").append("descricao", "Ração")
                .append("valor", new Decimal128(new BigDecimal("80.00"))).append("data", "2026-12-01")
                .append("pago", true), "lancamentos");
    }

    private String idPorNome(Pessoa pessoa, String tipo, String nome) throws Exception {
        return porNome(lista(requisicao("GET", CATEGORIAS + "?tipo=" + tipo, pessoa.access(), null)), nome)
                .path("id").asString();
    }

    private static JsonNode porNome(JsonNode lista, String nome) {
        for (var categoria : lista) {
            if (categoria.path("nome").asString().equals(nome)) {
                return categoria;
            }
        }
        throw new AssertionError("Categoria " + nome + " fora da lista");
    }

    private JsonNode lista(HttpResponse<String> resposta) throws Exception {
        assertThat(resposta.statusCode()).isEqualTo(200);
        return json.readTree(resposta.body());
    }

    private List<String> nomes(HttpResponse<String> resposta) throws Exception {
        var nomes = new ArrayList<String>();
        lista(resposta).forEach(categoria -> nomes.add(categoria.path("nome").asString()));
        return nomes;
    }

    private Pessoa cadastrarEEntrar() throws Exception {
        return new ClienteDaApi(porta).cadastrarEEntrar();
    }

    private HttpResponse<String> requisicao(String metodo, String caminho, String token, String corpo)
            throws Exception {
        return new ClienteDaApi(porta).requisicao(metodo, caminho, token, corpo);
    }
}
