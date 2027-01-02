package com.br.minhagranaapi.orcamento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.data.mongodb.core.query.Query.query;

import com.br.minhagranaapi.ClienteDaApi;
import com.br.minhagranaapi.ClienteDaApi.Pessoa;
import com.br.minhagranaapi.RelogioDeReferencia;
import com.br.minhagranaapi.TestcontainersConfiguration;
import java.net.http.HttpResponse;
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

/** HU-15 e HU-16 (MG-77): CRUD de orçamentos, gasto e status no mês e cópia do mês anterior. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class OrcamentoIT {

    private static final String ORCAMENTOS = "/api/v1/orcamentos";
    private static final String JANEIRO = "2027-01";
    private static final String FEVEREIRO = "2027-02";
    private static final String OUTRO_ID = "665f1c2a9b1e8a3d4c5b6a72";

    private final JsonMapper json = new JsonMapper();

    @LocalServerPort
    private int porta;

    @Autowired
    private MongoTemplate mongo;

    private ClienteDaApi api() {
        return new ClienteDaApi(porta);
    }

    private HttpResponse<String> chamar(String metodo, String caminho, Pessoa pessoa, String corpo) throws Exception {
        return api().requisicao(metodo, caminho, pessoa == null ? null : pessoa.access(), corpo);
    }

    private HttpResponse<String> criar(Pessoa pessoa, String categoriaId, String mes, String limite) throws Exception {
        return chamar("POST", ORCAMENTOS, pessoa, """
                {"categoriaId":"%s","mes":"%s","valorLimite":%s}
                """.formatted(categoriaId, mes, limite));
    }

    private JsonNode corpo(HttpResponse<String> resposta) throws Exception {
        return json.readTree(resposta.body());
    }

    private void lancarDespesa(Pessoa pessoa, String conta, String categoria, String valor, String data, boolean pago)
            throws Exception {
        var resposta = chamar("POST", "/api/v1/lancamentos", pessoa, """
                {"tipo":"DESPESA","descricao":"Compra","valor":%s,"data":"%s","contaId":"%s","categoriaId":"%s","pago":%s}
                """.formatted(valor, data, conta, categoria, pago));
        assertThat(resposta.statusCode()).isEqualTo(201);
    }

    @Test
    @DisplayName("MG-77 criar orçamento responde 201 com categoria, limite, gasto zero e status OK")
    void criaOrcamentoDeCategoriaDeDespesa() throws Exception {
        var pessoa = api().cadastrarEEntrar();
        var mercado = api().categoriaPadrao(pessoa, "DESPESA", "Mercado");

        var resposta = criar(pessoa, mercado, JANEIRO, "1350");

        assertThat(resposta.statusCode()).isEqualTo(201);
        assertThat(resposta.headers().firstValue("Location")).hasValueSatisfying(
                local -> assertThat(local).contains(ORCAMENTOS + "/"));
        var criado = corpo(resposta);
        assertThat(criado.path("id").asString()).matches("^[0-9a-f]{24}$");
        assertThat(criado.path("categoria").path("id").asString()).isEqualTo(mercado);
        assertThat(criado.path("categoria").path("nome").asString()).isEqualTo("Mercado");
        assertThat(criado.path("mes").asString()).isEqualTo(JANEIRO);
        assertThat(criado.path("valorLimite").decimalValue()).isEqualByComparingTo("1350.00");
        assertThat(criado.path("gasto").decimalValue()).isEqualByComparingTo("0");
        assertThat(criado.path("percentual").decimalValue()).isEqualByComparingTo("0");
        assertThat(criado.path("status").asString()).isEqualTo("OK");

        var documento = mongo.findOne(query(Criteria.where("_id").is(new ObjectId(criado.path("id").asString()))),
                Document.class, "orcamentos");
        assertThat(documento.get("usuarioId")).isEqualTo(pessoa.id());
        assertThat(documento.get("categoriaId")).isEqualTo(new ObjectId(mercado));
        assertThat(documento.getString("mes")).isEqualTo(JANEIRO);
        assertThat(documento.get("valorLimite")).isInstanceOf(Decimal128.class);
    }

    @Test
    @DisplayName("MG-77 listar calcula gasto (pagas e pendentes), percentual e status do mês, sem somar outros meses")
    void listaComGastoPercentualEStatus() throws Exception {
        var pessoa = api().cadastrarEEntrar();
        var conta = api().criarConta(pessoa, "Carteira", "0");
        var mercado = api().categoriaPadrao(pessoa, "DESPESA", "Mercado");
        var lazer = api().categoriaPadrao(pessoa, "DESPESA", "Lazer");
        var transporte = api().categoriaPadrao(pessoa, "DESPESA", "Transporte");
        assertThat(criar(pessoa, mercado, JANEIRO, "1350").statusCode()).isEqualTo(201);
        assertThat(criar(pessoa, lazer, JANEIRO, "100").statusCode()).isEqualTo(201);
        assertThat(criar(pessoa, transporte, JANEIRO, "100").statusCode()).isEqualTo(201);
        lancarDespesa(pessoa, conta, mercado, "1000.00", "2027-01-05", true);
        lancarDespesa(pessoa, conta, mercado, "142.37", "2027-01-31", false);
        lancarDespesa(pessoa, conta, mercado, "500.00", "2027-02-01", true);
        lancarDespesa(pessoa, conta, lazer, "99.99", "2027-01-10", true);
        lancarDespesa(pessoa, conta, transporte, "100.00", "2027-01-15", true);

        var resposta = chamar("GET", ORCAMENTOS + "?mes=" + JANEIRO, pessoa, null);

        assertThat(resposta.statusCode()).isEqualTo(200);
        var itens = corpo(resposta);
        assertThat(itens.size()).isEqualTo(3);
        for (var item : itens) {
            switch (item.path("categoria").path("nome").asString()) {
                case "Mercado" -> {
                    assertThat(item.path("gasto").decimalValue()).isEqualByComparingTo("1142.37");
                    assertThat(item.path("percentual").decimalValue()).isEqualByComparingTo("84.62");
                    assertThat(item.path("status").asString()).isEqualTo("ATENCAO");
                }
                case "Lazer" -> {
                    assertThat(item.path("percentual").decimalValue()).isEqualByComparingTo("99.99");
                    assertThat(item.path("status").asString()).isEqualTo("ATENCAO");
                }
                case "Transporte" -> {
                    assertThat(item.path("percentual").decimalValue()).isEqualByComparingTo("100.00");
                    assertThat(item.path("status").asString()).isEqualTo("ESTOURADO");
                }
                default -> throw new AssertionError("Categoria inesperada: " + item);
            }
        }
        var fevereiro = corpo(chamar("GET", ORCAMENTOS + "?mes=" + FEVEREIRO, pessoa, null));
        assertThat(fevereiro.size()).isEqualTo(0);
    }

    @Test
    @DisplayName("MG-77 listar sem mês usa o mês atual e só mostra os orçamentos do próprio usuário (RN05)")
    void listaSemMesEIsolaPorUsuario() throws Exception {
        var pessoa = api().cadastrarEEntrar();
        var outra = api().cadastrarEEntrar();
        var mercado = api().categoriaPadrao(pessoa, "DESPESA", "Mercado");
        var atual = RelogioDeReferencia.mesAtual().toString();
        var anterior = RelogioDeReferencia.mesAtual().minusMonths(1).toString();
        assertThat(criar(pessoa, mercado, anterior, "100").statusCode()).isEqualTo(201);

        var semOrcamentoNoMes = chamar("GET", ORCAMENTOS, pessoa, null);
        assertThat(semOrcamentoNoMes.statusCode()).isEqualTo(200);
        assertThat(corpo(semOrcamentoNoMes).size()).isEqualTo(0);

        assertThat(criar(pessoa, mercado, atual, "200").statusCode()).isEqualTo(201);
        var doMesAtual = corpo(chamar("GET", ORCAMENTOS, pessoa, null));
        assertThat(doMesAtual.size()).isEqualTo(1);
        assertThat(doMesAtual.path(0).path("mes").asString()).isEqualTo(atual);
        assertThat(corpo(chamar("GET", ORCAMENTOS, outra, null)).size()).isEqualTo(0);
        assertThat(corpo(chamar("GET", ORCAMENTOS + "?mes=" + anterior, outra, null)).size()).isEqualTo(0);
        assertThat(corpo(chamar("GET", ORCAMENTOS + "?mes=" + anterior, pessoa, null)).size()).isEqualTo(1);
    }

    @Test
    @DisplayName("MG-77 listar com mês inválido responde 400 e sem token responde 401")
    void listarComMesInvalidoOuSemTokenFalha() throws Exception {
        var pessoa = api().cadastrarEEntrar();

        var invalido = chamar("GET", ORCAMENTOS + "?mes=2027-13", pessoa, null);
        assertThat(invalido.statusCode()).isEqualTo(400);
        assertThat(api().camposComErro(invalido)).containsExactly("mes");
        assertThat(chamar("GET", ORCAMENTOS, null, null).statusCode()).isEqualTo(401);
    }

    @Test
    @DisplayName("MG-77 criar com dados inválidos responde 400 (valor, mês e categoria)")
    void criarComDadosInvalidosResponde400() throws Exception {
        var pessoa = api().cadastrarEEntrar();
        var mercado = api().categoriaPadrao(pessoa, "DESPESA", "Mercado");

        assertThat(api().camposComErro(criar(pessoa, mercado, JANEIRO, "0"))).containsExactly("valorLimite");
        assertThat(api().camposComErro(criar(pessoa, mercado, JANEIRO, "10.123"))).containsExactly("valorLimite");
        assertThat(api().camposComErro(criar(pessoa, mercado, JANEIRO, "-5"))).containsExactly("valorLimite");
        assertThat(api().camposComErro(criar(pessoa, mercado, "2027-13", "10"))).containsExactly("mes");
        assertThat(api().camposComErro(criar(pessoa, "abc", JANEIRO, "10"))).containsExactly("categoriaId");
        assertThat(api().camposComErro(chamar("POST", ORCAMENTOS, pessoa, "{}")))
                .containsExactlyInAnyOrder("categoriaId", "mes", "valorLimite");
        assertThat(criar(null, mercado, JANEIRO, "10").statusCode()).isEqualTo(401);
    }

    @Test
    @DisplayName("MG-77 categoria de receita responde 422, inexistente ou de outro usuário responde 404")
    void categoriaDeReceitaOuInexistenteFalha() throws Exception {
        var pessoa = api().cadastrarEEntrar();
        var outra = api().cadastrarEEntrar();
        var salario = api().categoriaPadrao(pessoa, "RECEITA", "Salário");
        var propria = chamar("POST", "/api/v1/categorias", outra, "{\"nome\":\"Pets\",\"tipo\":\"DESPESA\"}");
        var deOutra = corpo(propria).path("id").asString();

        assertThat(criar(pessoa, salario, JANEIRO, "10").statusCode()).isEqualTo(422);
        assertThat(criar(pessoa, OUTRO_ID, JANEIRO, "10").statusCode()).isEqualTo(404);
        assertThat(criar(pessoa, deOutra, JANEIRO, "10").statusCode()).isEqualTo(404);
    }

    @Test
    @DisplayName("MG-77 segundo orçamento da mesma categoria e mês responde 409 (RN12); outro mês é permitido")
    void orcamentoRepetidoResponde409() throws Exception {
        var pessoa = api().cadastrarEEntrar();
        var mercado = api().categoriaPadrao(pessoa, "DESPESA", "Mercado");
        assertThat(criar(pessoa, mercado, JANEIRO, "100").statusCode()).isEqualTo(201);

        assertThat(criar(pessoa, mercado, JANEIRO, "200").statusCode()).isEqualTo(409);
        assertThat(criar(pessoa, mercado, FEVEREIRO, "200").statusCode()).isEqualTo(201);
    }

    @Test
    @DisplayName("MG-77 editar altera só o limite e devolve gasto e status; 400 e 404")
    void editaOLimite() throws Exception {
        var pessoa = api().cadastrarEEntrar();
        var outra = api().cadastrarEEntrar();
        var conta = api().criarConta(pessoa, "Carteira", "0");
        var mercado = api().categoriaPadrao(pessoa, "DESPESA", "Mercado");
        var lazer = api().categoriaPadrao(pessoa, "DESPESA", "Lazer");
        var id = corpo(criar(pessoa, mercado, JANEIRO, "1000")).path("id").asString();
        lancarDespesa(pessoa, conta, mercado, "900.00", "2027-01-05", true);

        var resposta = chamar("PUT", ORCAMENTOS + "/" + id, pessoa,
                "{\"valorLimite\":1500.5,\"mes\":\"2030-05\",\"categoriaId\":\"" + lazer + "\"}");

        assertThat(resposta.statusCode()).isEqualTo(200);
        var editado = corpo(resposta);
        assertThat(editado.path("valorLimite").decimalValue()).isEqualByComparingTo("1500.50");
        assertThat(editado.path("mes").asString()).isEqualTo(JANEIRO);
        assertThat(editado.path("categoria").path("id").asString()).isEqualTo(mercado);
        assertThat(editado.path("gasto").decimalValue()).isEqualByComparingTo("900.00");
        assertThat(editado.path("percentual").decimalValue()).isEqualByComparingTo("59.98");
        assertThat(editado.path("status").asString()).isEqualTo("OK");

        assertThat(api().camposComErro(chamar("PUT", ORCAMENTOS + "/" + id, pessoa, "{\"valorLimite\":0}")))
                .containsExactly("valorLimite");
        assertThat(api().camposComErro(chamar("PUT", ORCAMENTOS + "/" + id, pessoa, "{\"valorLimite\":1.999}")))
                .containsExactly("valorLimite");
        assertThat(api().camposComErro(chamar("PUT", ORCAMENTOS + "/" + id, pessoa, "{}")))
                .containsExactly("valorLimite");
        assertThat(chamar("PUT", ORCAMENTOS + "/" + id, outra, "{\"valorLimite\":10}").statusCode()).isEqualTo(404);
        assertThat(chamar("PUT", ORCAMENTOS + "/" + OUTRO_ID, pessoa, "{\"valorLimite\":10}").statusCode())
                .isEqualTo(404);
        assertThat(chamar("PUT", ORCAMENTOS + "/" + id, null, "{\"valorLimite\":10}").statusCode()).isEqualTo(401);
    }

    @Test
    @DisplayName("MG-77 excluir responde 204 e depois 404; orçamento de outro usuário responde 404")
    void excluiOrcamento() throws Exception {
        var pessoa = api().cadastrarEEntrar();
        var outra = api().cadastrarEEntrar();
        var mercado = api().categoriaPadrao(pessoa, "DESPESA", "Mercado");
        var id = corpo(criar(pessoa, mercado, JANEIRO, "100")).path("id").asString();

        assertThat(chamar("DELETE", ORCAMENTOS + "/" + id, outra, null).statusCode()).isEqualTo(404);
        assertThat(chamar("DELETE", ORCAMENTOS + "/" + id, null, null).statusCode()).isEqualTo(401);
        assertThat(chamar("DELETE", ORCAMENTOS + "/" + id, pessoa, null).statusCode()).isEqualTo(204);
        assertThat(chamar("DELETE", ORCAMENTOS + "/" + id, pessoa, null).statusCode()).isEqualTo(404);
        assertThat(corpo(chamar("GET", ORCAMENTOS + "?mes=" + JANEIRO, pessoa, null)).size()).isEqualTo(0);
    }

    @Test
    @DisplayName("MG-77 copiar cria os orçamentos no mês de destino e mantém os que já existem")
    void copiaOrcamentosParaOutroMes() throws Exception {
        var pessoa = api().cadastrarEEntrar();
        var mercado = api().categoriaPadrao(pessoa, "DESPESA", "Mercado");
        var lazer = api().categoriaPadrao(pessoa, "DESPESA", "Lazer");
        assertThat(criar(pessoa, mercado, JANEIRO, "1350").statusCode()).isEqualTo(201);
        assertThat(criar(pessoa, lazer, JANEIRO, "300").statusCode()).isEqualTo(201);
        assertThat(criar(pessoa, lazer, FEVEREIRO, "999").statusCode()).isEqualTo(201);

        var resposta = chamar("POST", ORCAMENTOS + "/copiar?de=" + JANEIRO + "&para=" + FEVEREIRO, pessoa, null);

        assertThat(resposta.statusCode()).isEqualTo(201);
        var copiados = corpo(resposta);
        assertThat(copiados.size()).isEqualTo(1);
        assertThat(copiados.get(0).path("categoria").path("nome").asString()).isEqualTo("Mercado");
        assertThat(copiados.get(0).path("mes").asString()).isEqualTo(FEVEREIRO);
        assertThat(copiados.get(0).path("valorLimite").decimalValue()).isEqualByComparingTo("1350.00");
        var destino = corpo(chamar("GET", ORCAMENTOS + "?mes=" + FEVEREIRO, pessoa, null));
        assertThat(destino.size()).isEqualTo(2);
        for (var item : destino) {
            if (item.path("categoria").path("nome").asString().equals("Lazer")) {
                assertThat(item.path("valorLimite").decimalValue()).isEqualByComparingTo("999.00");
            }
        }
        var repetida = chamar("POST", ORCAMENTOS + "/copiar?de=" + JANEIRO + "&para=" + FEVEREIRO, pessoa, null);
        assertThat(repetida.statusCode()).isEqualTo(201);
        assertThat(corpo(repetida).size()).isEqualTo(0);
    }

    @Test
    @DisplayName("MG-77 copiar de mês sem orçamentos responde 201 com lista vazia")
    void copiarDeMesSemOrcamentosDevolveListaVazia() throws Exception {
        var pessoa = api().cadastrarEEntrar();

        var resposta = chamar("POST", ORCAMENTOS + "/copiar?de=2026-05&para=2026-06", pessoa, null);

        assertThat(resposta.statusCode()).isEqualTo(201);
        assertThat(corpo(resposta).size()).isEqualTo(0);
    }

    @Test
    @DisplayName("MG-77 copiar com meses iguais, ausentes ou inválidos responde 400")
    void copiarComParametrosInvalidosResponde400() throws Exception {
        var pessoa = api().cadastrarEEntrar();

        assertThat(api().camposComErro(chamar("POST", ORCAMENTOS + "/copiar?de=2027-01&para=2027-01", pessoa, null)))
                .containsExactly("para");
        assertThat(api().camposComErro(chamar("POST", ORCAMENTOS + "/copiar?de=2027-01", pessoa, null)))
                .containsExactly("para");
        assertThat(api().camposComErro(chamar("POST", ORCAMENTOS + "/copiar?de=2027-13&para=2027-02", pessoa, null)))
                .containsExactly("de");
        assertThat(chamar("POST", ORCAMENTOS + "/copiar?de=2027-01&para=2027-02", null, null).statusCode())
                .isEqualTo(401);
    }

    @Test
    @DisplayName("MG-77 copiar pula categoria desativada ou excluída e só copia do próprio usuário")
    void copiarPulaCategoriasInativasOuExcluidas() throws Exception {
        var pessoa = api().cadastrarEEntrar();
        var outra = api().cadastrarEEntrar();
        var mercado = api().categoriaPadrao(pessoa, "DESPESA", "Mercado");
        var desativada = categoriaPropria(pessoa, "Pets");
        var excluida = categoriaPropria(pessoa, "Viagens");
        for (var categoria : new String[] {mercado, desativada, excluida}) {
            assertThat(criar(pessoa, categoria, JANEIRO, "100").statusCode()).isEqualTo(201);
        }
        assertThat(chamar("PATCH", "/api/v1/categorias/" + desativada + "/desativar", pessoa, null).statusCode())
                .isEqualTo(204);
        assertThat(chamar("DELETE", "/api/v1/categorias/" + excluida, pessoa, null).statusCode()).isEqualTo(204);

        var copiados = corpo(chamar("POST", ORCAMENTOS + "/copiar?de=" + JANEIRO + "&para=" + FEVEREIRO, pessoa, null));

        assertThat(copiados.size()).isEqualTo(1);
        assertThat(copiados.get(0).path("categoria").path("id").asString()).isEqualTo(mercado);
        assertThat(corpo(chamar("POST", ORCAMENTOS + "/copiar?de=" + JANEIRO + "&para=" + FEVEREIRO, outra, null))
                .size()).isEqualTo(0);
    }

    private String categoriaPropria(Pessoa pessoa, String nome) throws Exception {
        var resposta = chamar("POST", "/api/v1/categorias", pessoa,
                "{\"nome\":\"%s\",\"tipo\":\"DESPESA\"}".formatted(nome));
        assertThat(resposta.statusCode()).isEqualTo(201);
        return corpo(resposta).path("id").asString();
    }
}
