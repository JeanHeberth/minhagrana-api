package com.br.minhagranaapi.lancamento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.data.mongodb.core.query.Query.query;

import com.br.minhagranaapi.TestcontainersConfiguration;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.UUID;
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

/** HU-10 Registrar receita ou despesa (MG-57). Os nomes citam os cenários do card de teste MG-58. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class LancamentoIT {

    private static final String SENHA = "SenhaDeTeste123";
    private static final String LANCAMENTOS = "/api/v1/lancamentos";
    private static final String CONTAS = "/api/v1/contas";
    private static final String CATEGORIAS = "/api/v1/categorias";

    private final HttpClient http = HttpClient.newHttpClient();
    private final JsonMapper json = new JsonMapper();

    @LocalServerPort
    private int porta;

    @Autowired
    private MongoTemplate mongo;

    @Test
    @DisplayName("MG-57 / TS-001 e TS-008 despesa paga responde 201 com Location, sem alertaOrcamento, e reduz o saldo")
    void despesaPagaReduzOSaldo() throws Exception {
        var pessoa = cadastrarEEntrar();
        var conta = criarConta(pessoa, "Nubank", "1000.00");
        var mercado = categoriaPadrao(pessoa, "DESPESA", "Mercado");

        var resposta = requisicao("POST", LANCAMENTOS, pessoa.access(), """
                {"tipo":"DESPESA","descricao":"  Mercado do mês ","valor":452.37,"data":"2026-12-01",
                 "contaId":"%s","categoriaId":"%s","observacao":"Compra grande"}
                """.formatted(conta, mercado));

        assertThat(resposta.statusCode()).isEqualTo(201);
        var criado = json.readTree(resposta.body());
        var id = criado.path("id").asString();
        assertThat(id).matches("^[0-9a-f]{24}$");
        assertThat(resposta.headers().firstValue("Location")).hasValueSatisfying(
                local -> assertThat(local).endsWith(LANCAMENTOS + "/" + id));
        assertThat(criado.path("tipo").asString()).isEqualTo("DESPESA");
        assertThat(criado.path("descricao").asString()).isEqualTo("Mercado do mês");
        assertThat(criado.path("valor").decimalValue()).isEqualByComparingTo("452.37");
        assertThat(criado.path("data").asString()).isEqualTo("2026-12-01");
        assertThat(criado.path("pago").asBoolean()).isTrue();
        assertThat(criado.path("observacao").asString()).isEqualTo("Compra grande");
        assertThat(criado.path("conta").path("id").asString()).isEqualTo(conta);
        assertThat(criado.path("conta").path("nome").asString()).isEqualTo("Nubank");
        assertThat(criado.path("categoria").path("id").asString()).isEqualTo(mercado);
        assertThat(criado.path("categoria").path("nome").asString()).isEqualTo("Mercado");
        assertThat(criado.path("criadoEm").asString()).isNotBlank();
        assertThat(criado.has("usuarioId")).isFalse();
        assertThat(criado.has("alertaOrcamento")).as("TS-008: alerta fica no MG-81").isFalse();

        var gravado = mongo.findOne(query(Criteria.where("_id").is(new ObjectId(id))), Document.class, "lancamentos");
        assertThat(gravado.get("usuarioId")).isEqualTo(pessoa.id());
        assertThat(gravado.get("contaId")).isEqualTo(new ObjectId(conta));
        assertThat(gravado.get("categoriaId")).isEqualTo(new ObjectId(mercado));
        assertThat(gravado.get("valor")).isEqualTo(new Decimal128(new BigDecimal("452.37")));
        assertThat(gravado.get("data")).isEqualTo("2026-12-01");

        assertThat(saldo(pessoa, conta)).isEqualByComparingTo("547.63");
    }

    @Test
    @DisplayName("MG-57 / TS-001 receita paga aumenta o saldo e pago é verdadeiro por padrão")
    void receitaPagaAumentaOSaldo() throws Exception {
        var pessoa = cadastrarEEntrar();
        var conta = criarConta(pessoa, "Nubank", "100");
        var salario = categoriaPadrao(pessoa, "RECEITA", "Salário");

        var resposta = lancar(pessoa, "RECEITA", "5000", "2026-12-05", conta, salario, null);

        assertThat(resposta.statusCode()).isEqualTo(201);
        assertThat(json.readTree(resposta.body()).path("pago").asBoolean()).isTrue();
        assertThat(saldo(pessoa, conta)).isEqualByComparingTo("5100.00");
    }

    @Test
    @DisplayName("MG-57 / TS-002 valor fora da RN03 responde 400 no campo valor e os limites são aceitos")
    void valorSegueRn03() throws Exception {
        var pessoa = cadastrarEEntrar();
        var conta = criarConta(pessoa, "Nubank", "0");
        var mercado = categoriaPadrao(pessoa, "DESPESA", "Mercado");

        for (var valor : new String[] {"0", "-1", "0.001", "1000000000", "1000000000.00", "\"dez\""}) {
            var resposta = lancar(pessoa, "DESPESA", valor, "2026-12-01", conta, mercado, null);
            assertThat(resposta.statusCode()).as(valor).isEqualTo(400);
            assertThat(campos(resposta)).as(valor).contains("valor");
        }
        assertThat(lancar(pessoa, "DESPESA", "0.01", "2026-12-01", conta, mercado, null).statusCode()).isEqualTo(201);
        var maximo = lancar(pessoa, "DESPESA", "999999999.99", "2026-12-01", conta, mercado, null);
        assertThat(maximo.statusCode()).isEqualTo(201);
        assertThat(json.readTree(maximo.body()).path("valor").decimalValue()).isEqualByComparingTo("999999999.99");
    }

    @Test
    @DisplayName("MG-57 / TS-003 data fora da RN14 responde 400 no campo data e os limites exatos são aceitos")
    void dataSegueRn14() throws Exception {
        var pessoa = cadastrarEEntrar();
        var conta = criarConta(pessoa, "Nubank", "0");
        var mercado = categoriaPadrao(pessoa, "DESPESA", "Mercado");
        var limite = LocalDate.now(ZoneId.of("America/Sao_Paulo")).plusYears(5);

        for (var data : new String[] {"1999-12-31", limite.plusDays(1).toString(), "2026-13-01", "01/12/2026"}) {
            var resposta = lancar(pessoa, "DESPESA", "10", data, conta, mercado, null);
            assertThat(resposta.statusCode()).as(data).isEqualTo(400);
            assertThat(campos(resposta)).as(data).contains("data");
        }
        assertThat(lancar(pessoa, "DESPESA", "10", "2000-01-01", conta, mercado, null).statusCode()).isEqualTo(201);
        assertThat(lancar(pessoa, "DESPESA", "10", limite.toString(), conta, mercado, null).statusCode()).isEqualTo(201);
    }

    @Test
    @DisplayName("MG-57 / TS-004 categoria de receita em despesa responde 422 (RN09)")
    void categoriaDeTipoDiferenteResponde422() throws Exception {
        var pessoa = cadastrarEEntrar();
        var conta = criarConta(pessoa, "Nubank", "0");
        var salario = categoriaPadrao(pessoa, "RECEITA", "Salário");
        var mercado = categoriaPadrao(pessoa, "DESPESA", "Mercado");

        for (var resposta : new HttpResponse[] {
                lancar(pessoa, "DESPESA", "10", "2026-12-01", conta, salario, null),
                lancar(pessoa, "RECEITA", "10", "2026-12-01", conta, mercado, null)}) {
            assertThat(resposta.statusCode()).isEqualTo(422);
            var problema = json.readTree((String) resposta.body());
            assertThat(problema.path("type").asString()).isEqualTo("https://minhagrana.dev/erros/regra-de-negócio");
            assertThat(problema.path("detail").asString()).isEqualTo("O tipo da categoria deve ser igual ao do lançamento.");
        }
        assertThat(mongo.count(query(Criteria.where("usuarioId").is(pessoa.id())), "lancamentos")).isZero();
    }

    @Test
    @DisplayName("MG-57 / TS-005 e TS-007 conta arquivada responde 422 (RN07, reteste do TS-004 do MG-50)")
    void contaArquivadaResponde422() throws Exception {
        var pessoa = cadastrarEEntrar();
        var conta = criarConta(pessoa, "Antiga", "0");
        var mercado = categoriaPadrao(pessoa, "DESPESA", "Mercado");
        assertThat(requisicao("PATCH", CONTAS + "/" + conta + "/arquivar", pessoa.access(), null).statusCode())
                .isEqualTo(204);

        var resposta = lancar(pessoa, "DESPESA", "10", "2026-12-01", conta, mercado, null);

        assertThat(resposta.statusCode()).isEqualTo(422);
        assertThat(json.readTree(resposta.body()).path("detail").asString())
                .isEqualTo("A conta está arquivada e não aceita lançamentos.");
        assertThat(mongo.count(query(Criteria.where("usuarioId").is(pessoa.id())), "lancamentos")).isZero();

        assertThat(requisicao("PATCH", CONTAS + "/" + conta + "/desarquivar", pessoa.access(), null).statusCode())
                .isEqualTo(204);
        assertThat(lancar(pessoa, "DESPESA", "10", "2026-12-01", conta, mercado, null).statusCode()).isEqualTo(201);
    }

    @Test
    @DisplayName("MG-57 / TS-006 pendente não altera o saldo até PATCH /pagar")
    void pendenteSoAlteraOSaldoDepoisDePago() throws Exception {
        var pessoa = cadastrarEEntrar();
        var conta = criarConta(pessoa, "Nubank", "1000");
        var moradia = categoriaPadrao(pessoa, "DESPESA", "Moradia");

        var criacao = lancar(pessoa, "DESPESA", "800", "2026-12-10", conta, moradia, false);
        assertThat(criacao.statusCode()).isEqualTo(201);
        var id = json.readTree(criacao.body()).path("id").asString();
        assertThat(json.readTree(criacao.body()).path("pago").asBoolean()).isFalse();
        assertThat(saldo(pessoa, conta)).isEqualByComparingTo("1000.00");

        var pagamento = requisicao("PATCH", LANCAMENTOS + "/" + id + "/pagar", pessoa.access(), null);
        assertThat(pagamento.statusCode()).isEqualTo(200);
        var pago = json.readTree(pagamento.body());
        assertThat(pago.path("id").asString()).isEqualTo(id);
        assertThat(pago.path("pago").asBoolean()).isTrue();
        assertThat(pago.path("data").asString()).isEqualTo("2026-12-10");
        assertThat(pago.path("conta").path("nome").asString()).isEqualTo("Nubank");
        assertThat(pago.path("categoria").path("nome").asString()).isEqualTo("Moradia");
        assertThat(saldo(pessoa, conta)).isEqualByComparingTo("200.00");

        assertThat(requisicao("PATCH", LANCAMENTOS + "/" + id + "/pagar", pessoa.access(), null).statusCode())
                .isEqualTo(200);
        assertThat(saldo(pessoa, conta)).isEqualByComparingTo("200.00");
    }

    @Test
    @DisplayName("MG-57 / TS-009 pagar com data substitui a data; sem body mantém; data fora da RN14 responde 400 (P1)")
    void pagarComDataSubstituiADataDoLancamento() throws Exception {
        var pessoa = cadastrarEEntrar();
        var conta = criarConta(pessoa, "Nubank", "1000");
        var moradia = categoriaPadrao(pessoa, "DESPESA", "Moradia");
        var id = json.readTree(lancar(pessoa, "DESPESA", "300", "2026-12-10", conta, moradia, false).body())
                .path("id").asString();
        var limite = LocalDate.now(ZoneId.of("America/Sao_Paulo")).plusYears(5);

        for (var data : new String[] {"1999-12-31", limite.plusDays(1).toString(), "10/12/2026"}) {
            var resposta = requisicao("PATCH", LANCAMENTOS + "/" + id + "/pagar", pessoa.access(),
                    "{\"data\":\"" + data + "\"}");
            assertThat(resposta.statusCode()).as(data).isEqualTo(400);
            assertThat(campos(resposta)).as(data).contains("data");
        }
        assertThat(saldo(pessoa, conta)).isEqualByComparingTo("1000.00");

        var pagamento = requisicao("PATCH", LANCAMENTOS + "/" + id + "/pagar", pessoa.access(), "{\"data\":\"2026-12-15\"}");
        assertThat(pagamento.statusCode()).isEqualTo(200);
        var pago = json.readTree(pagamento.body());
        assertThat(pago.path("pago").asBoolean()).isTrue();
        assertThat(pago.path("data").asString()).isEqualTo("2026-12-15");
        assertThat(saldo(pessoa, conta)).isEqualByComparingTo("700.00");
        var gravado = mongo.findOne(query(Criteria.where("_id").is(new ObjectId(id))), Document.class, "lancamentos");
        assertThat(gravado.getString("data")).isEqualTo("2026-12-15");

        var semData = requisicao("PATCH", LANCAMENTOS + "/" + id + "/pagar", pessoa.access(), "{}");
        assertThat(semData.statusCode()).isEqualTo(200);
        assertThat(json.readTree(semData.body()).path("data").asString()).isEqualTo("2026-12-15");
    }

    @Test
    @DisplayName("MG-57 / TS-010 categoria desativada responde 422 e categoria de outro usuário 404 (P2)")
    void categoriaDesativadaResponde422() throws Exception {
        var pessoa = cadastrarEEntrar();
        var conta = criarConta(pessoa, "Nubank", "0");
        var pets = json.readTree(requisicao("POST", CATEGORIAS, pessoa.access(),
                "{\"nome\":\"Pets\",\"tipo\":\"DESPESA\"}").body()).path("id").asString();
        assertThat(requisicao("PATCH", CATEGORIAS + "/" + pets + "/desativar", pessoa.access(), null).statusCode())
                .isEqualTo(204);

        var resposta = lancar(pessoa, "DESPESA", "10", "2026-12-01", conta, pets, null);

        assertThat(resposta.statusCode()).isEqualTo(422);
        assertThat(json.readTree(resposta.body()).path("detail").asString())
                .isEqualTo("A categoria está desativada e não aceita lançamentos.");
        assertThat(mongo.count(query(Criteria.where("usuarioId").is(pessoa.id())), "lancamentos")).isZero();

        assertThat(requisicao("PATCH", CATEGORIAS + "/" + pets + "/ativar", pessoa.access(), null).statusCode())
                .isEqualTo(204);
        assertThat(lancar(pessoa, "DESPESA", "10", "2026-12-01", conta, pets, null).statusCode()).isEqualTo(201);
    }

    @Test
    @DisplayName("MG-57 / TS-011 parcelas de 2 a 48 respondem 422 até o MG-73; fora disso 400 no campo parcelas (P3)")
    void parcelamentoAindaNaoDisponivel() throws Exception {
        var pessoa = cadastrarEEntrar();
        var conta = criarConta(pessoa, "Nubank", "0");
        var compras = categoriaPadrao(pessoa, "DESPESA", "Compras");
        var corpo = "{\"tipo\":\"DESPESA\",\"descricao\":\"TV\",\"valor\":1200,\"data\":\"2026-12-01\","
                + "\"contaId\":\"" + conta + "\",\"categoriaId\":\"" + compras + "\",\"parcelas\":%s}";

        for (var parcelas : new String[] {"2", "48"}) {
            var resposta = requisicao("POST", LANCAMENTOS, pessoa.access(), corpo.formatted(parcelas));
            assertThat(resposta.statusCode()).as(parcelas).isEqualTo(422);
            assertThat(json.readTree(resposta.body()).path("detail").asString())
                    .isEqualTo("Parcelamento ainda não disponível");
        }
        for (var parcelas : new String[] {"1", "49", "0", "-2"}) {
            var resposta = requisicao("POST", LANCAMENTOS, pessoa.access(), corpo.formatted(parcelas));
            assertThat(resposta.statusCode()).as(parcelas).isEqualTo(400);
            assertThat(campos(resposta)).as(parcelas).contains("parcelas");
        }
        assertThat(mongo.count(query(Criteria.where("usuarioId").is(pessoa.id())), "lancamentos")).isZero();
        assertThat(saldo(pessoa, conta)).isEqualByComparingTo("0.00");
    }

    @Test
    @DisplayName("MG-57 conta, categoria ou lançamento de outro usuário responde 404 (RN05)")
    void recursosDeOutroUsuarioRespondem404() throws Exception {
        var dona = cadastrarEEntrar();
        var intrusa = cadastrarEEntrar();
        var contaDaDona = criarConta(dona, "Nubank", "0");
        var contaDaIntrusa = criarConta(intrusa, "Inter", "0");
        var mercado = categoriaPadrao(dona, "DESPESA", "Mercado");
        var pets = json.readTree(requisicao("POST", CATEGORIAS, dona.access(),
                "{\"nome\":\"Pets\",\"tipo\":\"DESPESA\"}").body()).path("id").asString();
        var lancamento = json.readTree(lancar(dona, "DESPESA", "10", "2026-12-01", contaDaDona, mercado, false).body())
                .path("id").asString();

        var respostas = new ArrayList<HttpResponse<String>>();
        respostas.add(lancar(intrusa, "DESPESA", "10", "2026-12-01", contaDaDona, mercado, null));
        respostas.add(lancar(intrusa, "DESPESA", "10", "2026-12-01", contaDaIntrusa, pets, null));
        respostas.add(lancar(intrusa, "DESPESA", "10", "2026-12-01", new ObjectId().toHexString(), mercado, null));
        respostas.add(requisicao("PATCH", LANCAMENTOS + "/" + lancamento + "/pagar", intrusa.access(), null));
        respostas.add(requisicao("PATCH", LANCAMENTOS + "/nao-e-um-id/pagar", intrusa.access(), null));
        respostas.add(requisicao("PATCH", LANCAMENTOS + "/" + lancamento + "/pagar", intrusa.access(),
                "{\"data\":\"1999-12-31\"}"));
        for (var resposta : respostas) {
            assertThat(resposta.statusCode()).as(resposta.request().method() + " " + resposta.request().uri())
                    .isEqualTo(404);
            assertThat(json.readTree(resposta.body()).path("type").asString())
                    .isEqualTo("https://minhagrana.dev/erros/não-encontrado");
        }
        assertThat(mongo.count(query(Criteria.where("usuarioId").is(intrusa.id())), "lancamentos")).isZero();
        var original = mongo.findOne(query(Criteria.where("_id").is(new ObjectId(lancamento))), Document.class,
                "lancamentos");
        assertThat(original.getBoolean("pago")).isFalse();
    }

    @Test
    @DisplayName("MG-57 payload inválido responde 400 indicando o campo")
    void payloadInvalidoIndicaOCampo() throws Exception {
        var pessoa = cadastrarEEntrar();
        var conta = criarConta(pessoa, "Nubank", "0");
        var mercado = categoriaPadrao(pessoa, "DESPESA", "Mercado");
        var valido = "\"valor\":10,\"data\":\"2026-12-01\",\"contaId\":\"%s\",\"categoriaId\":\"%s\"".formatted(conta, mercado);

        campoInvalido(pessoa, "{\"descricao\":\"A\"," + valido + "}", "tipo");
        campoInvalido(pessoa, "{\"tipo\":\"TRANSFERENCIA_SAIDA\",\"descricao\":\"A\"," + valido + "}", "tipo");
        campoInvalido(pessoa, "{\"tipo\":\"DESPESA\"," + valido + "}", "descricao");
        campoInvalido(pessoa, "{\"tipo\":\"DESPESA\",\"descricao\":\"   \"," + valido + "}", "descricao");
        campoInvalido(pessoa, "{\"tipo\":\"DESPESA\",\"descricao\":\"" + "d".repeat(121) + "\"," + valido + "}",
                "descricao");
        campoInvalido(pessoa, "{\"tipo\":\"DESPESA\",\"descricao\":\"A\",\"data\":\"2026-12-01\",\"contaId\":\""
                + conta + "\",\"categoriaId\":\"" + mercado + "\"}", "valor");
        campoInvalido(pessoa, "{\"tipo\":\"DESPESA\",\"descricao\":\"A\",\"valor\":10,\"contaId\":\"" + conta
                + "\",\"categoriaId\":\"" + mercado + "\"}", "data");
        campoInvalido(pessoa, "{\"tipo\":\"DESPESA\",\"descricao\":\"A\",\"valor\":10,\"data\":\"2026-12-01\","
                + "\"categoriaId\":\"" + mercado + "\"}", "contaId");
        campoInvalido(pessoa, "{\"tipo\":\"DESPESA\",\"descricao\":\"A\",\"valor\":10,\"data\":\"2026-12-01\","
                + "\"contaId\":\"" + conta + "\"}", "categoriaId");
        campoInvalido(pessoa, "{\"tipo\":\"DESPESA\",\"descricao\":\"A\",\"valor\":10,\"data\":\"2026-12-01\","
                + "\"contaId\":\"xyz\",\"categoriaId\":\"" + mercado + "\"}", "contaId");
        campoInvalido(pessoa, "{\"tipo\":\"DESPESA\",\"descricao\":\"A\"," + valido + ",\"observacao\":\""
                + "o".repeat(501) + "\"}", "observacao");

        var limites = requisicao("POST", LANCAMENTOS, pessoa.access(), "{\"tipo\":\"DESPESA\",\"descricao\":\""
                + "d".repeat(120) + "\"," + valido + ",\"observacao\":\"" + "o".repeat(500) + "\"}");
        assertThat(limites.statusCode()).isEqualTo(201);
    }

    @Test
    @DisplayName("MG-57 sem token ou com token inválido responde 401")
    void exigeBearer() throws Exception {
        var id = new ObjectId().toHexString();
        for (var token : new String[] {null, "token-invalido"}) {
            assertThat(requisicao("POST", LANCAMENTOS, token, "{}").statusCode()).isEqualTo(401);
            assertThat(requisicao("PATCH", LANCAMENTOS + "/" + id + "/pagar", token, null).statusCode()).isEqualTo(401);
        }
    }

    @Test
    @DisplayName("MG-57 Swagger publica criarLancamento e pagarLancamento")
    void swaggerPublicaOperacoes() throws Exception {
        var caminhos = json.readTree(requisicao("GET", "/v3/api-docs", null, null).body()).path("paths");

        assertThat(caminhos.path(LANCAMENTOS).path("post").path("operationId").asString()).isEqualTo("criarLancamento");
        assertThat(caminhos.path(LANCAMENTOS + "/{id}/pagar").path("patch").path("operationId").asString())
                .isEqualTo("pagarLancamento");
        assertThat(caminhos.path(LANCAMENTOS).path("post").path("security").path(0).has("bearerAuth")).isTrue();
    }

    private void campoInvalido(Pessoa pessoa, String corpo, String campo) throws Exception {
        var resposta = requisicao("POST", LANCAMENTOS, pessoa.access(), corpo);
        assertThat(resposta.statusCode()).as(corpo).isEqualTo(400);
        assertThat(campos(resposta)).as(corpo).contains(campo);
    }

    private ArrayList<String> campos(HttpResponse<String> resposta) throws Exception {
        var problema = json.readTree(resposta.body());
        assertThat(problema.path("type").asString()).isEqualTo("https://minhagrana.dev/erros/dados-inválidos");
        var campos = new ArrayList<String>();
        problema.path("erros").forEach(erro -> campos.add(erro.path("campo").asString()));
        return campos;
    }

    private HttpResponse<String> lancar(Pessoa pessoa, String tipo, String valor, String data, String conta,
            String categoria, Boolean pago) throws Exception {
        var pagoJson = pago == null ? "" : ",\"pago\":" + pago;
        return requisicao("POST", LANCAMENTOS, pessoa.access(), """
                {"tipo":"%s","descricao":"Teste","valor":%s,"data":"%s","contaId":"%s","categoriaId":"%s"%s}
                """.formatted(tipo, valor, data, conta, categoria, pagoJson));
    }

    private BigDecimal saldo(Pessoa pessoa, String conta) throws Exception {
        var resposta = requisicao("GET", CONTAS + "/" + conta, pessoa.access(), null);
        assertThat(resposta.statusCode()).isEqualTo(200);
        return json.readTree(resposta.body()).path("saldoAtual").decimalValue();
    }

    private String criarConta(Pessoa pessoa, String nome, String saldoInicial) throws Exception {
        var resposta = requisicao("POST", CONTAS, pessoa.access(), """
                {"nome":"%s","tipo":"CORRENTE","saldoInicial":%s}
                """.formatted(nome, saldoInicial));
        assertThat(resposta.statusCode()).isEqualTo(201);
        return json.readTree(resposta.body()).path("id").asString();
    }

    private String categoriaPadrao(Pessoa pessoa, String tipo, String nome) throws Exception {
        var resposta = requisicao("GET", CATEGORIAS + "?tipo=" + tipo, pessoa.access(), null);
        assertThat(resposta.statusCode()).isEqualTo(200);
        for (JsonNode categoria : json.readTree(resposta.body())) {
            if (categoria.path("nome").asString().equals(nome)) {
                return categoria.path("id").asString();
            }
        }
        throw new AssertionError("Categoria padrão " + nome + " não encontrada");
    }

    private Pessoa cadastrarEEntrar() throws Exception {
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

    private HttpResponse<String> requisicao(String metodo, String caminho, String token, String corpo)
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

    private record Pessoa(ObjectId id, String access) {
    }
}
