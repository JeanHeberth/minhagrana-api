package com.br.minhagranaapi.lancamento;

import static org.assertj.core.api.Assertions.assertThat;

import com.br.minhagranaapi.ClienteDaApi;
import com.br.minhagranaapi.ClienteDaApi.Pessoa;
import com.br.minhagranaapi.TestcontainersConfiguration;
import java.math.BigDecimal;
import java.net.URLEncoder;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.bson.Document;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** HU-11 Listar e filtrar lançamentos (MG-61). Os nomes citam os cenários do card de teste MG-62. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class ListagemDeLancamentosIT {

    private static final String LANCAMENTOS = "/api/v1/lancamentos";

    private final JsonMapper json = new JsonMapper();

    @LocalServerPort
    private int porta;

    @org.springframework.beans.factory.annotation.Autowired
    private org.springframework.data.mongodb.core.MongoTemplate mongo;

    private ClienteDaApi api() {
        return new ClienteDaApi(porta);
    }

    private record Massa(Pessoa pessoa, String nubank, String inter, String mercado, String moradia, String salario) {
    }

    private Massa massa() throws Exception {
        var pessoa = api().cadastrarEEntrar();
        return new Massa(pessoa, conta(pessoa, "Nubank"), conta(pessoa, "Inter"),
                categoria(pessoa, "DESPESA", "Mercado"), categoria(pessoa, "DESPESA", "Moradia"),
                categoria(pessoa, "RECEITA", "Salário"));
    }

    private static LocalDate diaDoMesAtual(int dia) {
        return YearMonth.now(ZoneId.of("America/Sao_Paulo")).atDay(dia);
    }

    @Test
    @DisplayName("MG-61 / TS-001 sem filtros traz o mês atual, por data decrescente, 20 por página")
    void semFiltrosTrazOMesAtual() throws Exception {
        var m = massa();
        for (int dia = 1; dia <= 25; dia++) {
            lancar(m.pessoa(), "DESPESA", "10", diaDoMesAtual(Math.min(dia, 28)), m.nubank(), m.mercado(), "Item " + dia,
                    true);
        }
        lancar(m.pessoa(), "DESPESA", "999", diaDoMesAtual(1).minusDays(1), m.nubank(), m.mercado(), "Mês anterior", true);
        lancar(m.pessoa(), "DESPESA", "999", diaDoMesAtual(1).plusMonths(1), m.nubank(), m.mercado(), "Mês seguinte", true);

        var pagina = listar(m.pessoa(), "");

        assertThat(pagina.path("page").asInt()).isZero();
        assertThat(pagina.path("size").asInt()).isEqualTo(20);
        assertThat(pagina.path("totalElements").asLong()).isEqualTo(25);
        assertThat(pagina.path("totalPages").asInt()).isEqualTo(2);
        var datas = datas(pagina);
        assertThat(datas).hasSize(20).isSortedAccordingTo(Comparator.reverseOrder());
        assertThat(datas).allSatisfy(data -> assertThat(data).startsWith(YearMonth.now(ZoneId.of("America/Sao_Paulo")).toString()));
        var primeiro = pagina.path("content").path(0);
        assertThat(primeiro.path("conta").path("nome").asString()).isEqualTo("Nubank");
        assertThat(primeiro.path("categoria").path("nome").asString()).isEqualTo("Mercado");
        assertThat(primeiro.path("tipo").asString()).isEqualTo("DESPESA");
        assertThat(primeiro.has("usuarioId")).isFalse();

        assertThat(datas(listar(m.pessoa(), "?page=1")).size()).isEqualTo(5);
    }

    @ParameterizedTest(name = "sort={0}")
    @ValueSource(strings = {"data,desc", "data,asc", "valor,desc", "valor,asc"})
    @DisplayName("MG-227 / CA2 a listagem usa o índice de usuarioId e data e só examina o período")
    void listagemExaminaSoOPeriodo(String sort) throws Exception {
        var m = massa();
        for (int meses = 0; meses <= 5; meses++) {
            lancar(m.pessoa(), "DESPESA", "10", diaDoMesAtual(10).minusMonths(meses), m.nubank(), m.mercado(),
                    "Item " + meses, true);
        }

        mongo.executeCommand(new Document("profile", 2));
        try {
            assertThat(listar(m.pessoa(), "?sort=" + sort).path("totalElements").asLong()).isEqualTo(1);
        } finally {
            mongo.executeCommand(new Document("profile", 0));
        }

        var consultas = mongo.getCollection("system.profile")
                .find(new Document("command.find", "lancamentos").append("command.sort", new Document("$exists", true)))
                .sort(new Document("ts", -1))
                .limit(1)
                .first();
        assertThat(consultas).isNotNull();
        assertThat(consultas.getInteger("docsExamined")).isEqualTo(1);
    }

    @Test
    @DisplayName("MG-61 / TS-002 filtros combinados trazem só os itens que atendem a todos")
    void filtrosCombinados() throws Exception {
        var m = massa();
        var dia = LocalDate.of(2026, 11, 10);
        lancar(m.pessoa(), "DESPESA", "100", dia, m.nubank(), m.mercado(), "Mercado do mês", false);
        lancar(m.pessoa(), "DESPESA", "50", dia, m.nubank(), m.mercado(), "Mercado do mês", true);
        lancar(m.pessoa(), "DESPESA", "70", dia, m.inter(), m.mercado(), "Mercado do mês", false);
        lancar(m.pessoa(), "DESPESA", "900", dia, m.nubank(), m.moradia(), "Aluguel do mercado", false);
        lancar(m.pessoa(), "DESPESA", "20", dia, m.nubank(), m.mercado(), "Padaria", false);
        lancar(m.pessoa(), "RECEITA", "5000", dia, m.nubank(), m.salario(), "Salário do mercado", false);

        var filtro = "?inicio=2026-11-01&fim=2026-11-30&contaId=%s&categoriaId=%s&tipo=DESPESA&pago=false&busca=MERCADO"
                .formatted(m.nubank(), m.mercado());
        var pagina = listar(m.pessoa(), filtro);

        assertThat(pagina.path("totalElements").asLong()).isEqualTo(1);
        var item = pagina.path("content").path(0);
        assertThat(item.path("valor").decimalValue()).isEqualByComparingTo("100");
        assertThat(item.path("pago").asBoolean()).isFalse();
        assertThat(item.path("conta").path("id").asString()).isEqualTo(m.nubank());

        assertThat(listar(m.pessoa(), "?inicio=2026-11-01&fim=2026-11-30&busca=mercado").path("totalElements").asLong())
                .isEqualTo(5);
        assertThat(listar(m.pessoa(), "?inicio=2026-11-01&fim=2026-11-30&tipo=RECEITA").path("totalElements").asLong())
                .isEqualTo(1);
        assertThat(listar(m.pessoa(), "?inicio=2026-11-01&fim=2026-11-30&pago=true").path("totalElements").asLong())
                .isEqualTo(1);
        assertThat(listar(m.pessoa(), "?inicio=2026-11-01&fim=2026-11-30&busca=" + codificar("(.*")).path("totalElements")
                .asLong()).isZero();
        assertThat(listar(m.pessoa(), "?inicio=2026-11-11&fim=2026-11-30").path("totalElements").asLong()).isZero();
        assertThat(listar(m.pessoa(), "?inicio=2026-11-10&fim=2026-11-10").path("totalElements").asLong()).isEqualTo(6);
    }

    @Test
    @DisplayName("MG-61 / TS-003 page e size calculam totalElements e totalPages")
    void paginacao() throws Exception {
        var m = massa();
        for (int i = 1; i <= 7; i++) {
            lancar(m.pessoa(), "DESPESA", String.valueOf(i), LocalDate.of(2026, 10, i), m.nubank(), m.mercado(), "Item " + i,
                    true);
        }
        var periodo = "?inicio=2026-10-01&fim=2026-10-31";

        var segunda = listar(m.pessoa(), periodo + "&page=1&size=3");
        assertThat(segunda.path("page").asInt()).isEqualTo(1);
        assertThat(segunda.path("size").asInt()).isEqualTo(3);
        assertThat(segunda.path("totalElements").asLong()).isEqualTo(7);
        assertThat(segunda.path("totalPages").asInt()).isEqualTo(3);
        assertThat(datas(segunda)).containsExactly("2026-10-04", "2026-10-03", "2026-10-02");

        assertThat(datas(listar(m.pessoa(), periodo + "&page=2&size=3"))).containsExactly("2026-10-01");
        assertThat(datas(listar(m.pessoa(), periodo + "&page=3&size=3"))).isEmpty();
        assertThat(listar(m.pessoa(), periodo + "&size=100").path("content").size()).isEqualTo(7);
        assertThat(listar(m.pessoa(), periodo + "&size=1").path("totalPages").asInt()).isEqualTo(7);
    }

    @Test
    @DisplayName("MG-61 ordenações do contrato: data, valor e descrição")
    void ordenacoes() throws Exception {
        var m = massa();
        lancar(m.pessoa(), "DESPESA", "30", LocalDate.of(2026, 9, 2), m.nubank(), m.mercado(), "banana", true);
        lancar(m.pessoa(), "DESPESA", "5.50", LocalDate.of(2026, 9, 3), m.nubank(), m.mercado(), "Abacaxi", true);
        lancar(m.pessoa(), "DESPESA", "100", LocalDate.of(2026, 9, 1), m.nubank(), m.mercado(), "cenoura", true);
        var periodo = "?inicio=2026-09-01&fim=2026-09-30&sort=";

        assertThat(datas(listar(m.pessoa(), periodo + "data,asc"))).containsExactly("2026-09-01", "2026-09-02", "2026-09-03");
        assertThat(datas(listar(m.pessoa(), periodo + "data,desc"))).containsExactly("2026-09-03", "2026-09-02", "2026-09-01");
        assertThat(valores(listar(m.pessoa(), periodo + "valor,asc"))).containsExactly("5.50", "30.00", "100.00");
        assertThat(valores(listar(m.pessoa(), periodo + "valor,desc"))).containsExactly("100.00", "30.00", "5.50");
        assertThat(descricoes(listar(m.pessoa(), periodo + "descricao,asc"))).containsExactly("Abacaxi", "banana", "cenoura");
    }

    @Test
    @DisplayName("MG-61 / TS-004 e TS-007 totais seguem o filtro, com pendentes sem pago e sem transferências (P1)")
    void totaisSeguemOFiltro() throws Exception {
        var m = massa();
        var dia = LocalDate.of(2026, 7, 10);
        lancar(m.pessoa(), "RECEITA", "5000", dia, m.nubank(), m.salario(), "Salário", true);
        lancar(m.pessoa(), "RECEITA", "300.50", dia, m.nubank(), m.salario(), "Freela a receber", false);
        lancar(m.pessoa(), "DESPESA", "1200", dia, m.nubank(), m.moradia(), "Aluguel", true);
        lancar(m.pessoa(), "DESPESA", "450.25", dia, m.inter(), m.mercado(), "Mercado", false);
        transferir(m, dia, "700");
        var periodo = "?inicio=2026-07-01&fim=2026-07-31";

        assertThat(totais(listar(m.pessoa(), periodo))).containsExactly("5300.50", "1650.25", "3650.25");
        assertThat(totais(listar(m.pessoa(), periodo + "&pago=true"))).containsExactly("5000.00", "1200.00", "3800.00");
        assertThat(totais(listar(m.pessoa(), periodo + "&pago=false"))).containsExactly("300.50", "450.25", "-149.75");
        assertThat(totais(listar(m.pessoa(), periodo + "&tipo=DESPESA"))).containsExactly("0.00", "1650.25", "-1650.25");
        assertThat(totais(listar(m.pessoa(), periodo + "&tipo=TRANSFERENCIA_SAIDA"))).containsExactly("0.00", "0.00", "0.00");
        assertThat(listar(m.pessoa(), periodo + "&tipo=TRANSFERENCIA_SAIDA").path("totalElements").asLong()).isEqualTo(1);

        var paginaPequena = listar(m.pessoa(), periodo + "&size=1&page=3");
        assertThat(totais(paginaPequena)).as("totais do filtro inteiro, não só da página")
                .containsExactly("5300.50", "1650.25", "3650.25");
        assertThat(totais(listar(m.pessoa(), "?inicio=2026-08-01&fim=2026-08-31"))).containsExactly("0.00", "0.00", "0.00");
    }

    @Test
    @DisplayName("MG-61 / TS-008 conta ou categoria de outro usuário ou inexistente no filtro respondem 200 vazio (P2)")
    void filtroComIdDeOutroUsuarioOuInexistente() throws Exception {
        var dona = massa();
        var outra = massa();
        var dia = LocalDate.of(2026, 6, 5);
        lancar(dona.pessoa(), "DESPESA", "10", dia, dona.nubank(), dona.mercado(), "Da dona", true);
        lancar(outra.pessoa(), "DESPESA", "20", dia, outra.nubank(), outra.mercado(), "Da outra", true);
        var pets = json.readTree(api().requisicao("POST", "/api/v1/categorias", outra.pessoa().access(),
                "{\"nome\":\"Pets\",\"tipo\":\"DESPESA\"}").body()).path("id").asString();
        var periodo = "?inicio=2026-06-01&fim=2026-06-30";

        var respostas = new ArrayList<String>();
        for (var filtro : List.of("&contaId=" + outra.nubank(), "&categoriaId=" + pets,
                "&contaId=" + new org.bson.types.ObjectId().toHexString(),
                "&categoriaId=" + new org.bson.types.ObjectId().toHexString())) {
            var resposta = api().requisicao("GET", LANCAMENTOS + periodo + filtro, dona.pessoa().access(), null);
            assertThat(resposta.statusCode()).as(filtro).isEqualTo(200);
            var pagina = json.readTree(resposta.body());
            assertThat(pagina.path("content").size()).as(filtro).isZero();
            assertThat(pagina.path("totalElements").asLong()).as(filtro).isZero();
            assertThat(pagina.path("totalPages").asInt()).as(filtro).isZero();
            assertThat(totais(pagina)).as(filtro).containsExactly("0.00", "0.00", "0.00");
            respostas.add(resposta.body());
        }
        assertThat(respostas).as("mesma resposta para id de outro usuário e inexistente").containsOnly(respostas.get(0));
    }

    @Test
    @DisplayName("MG-61 / TS-009 busca sem espaços nas pontas, sem diferenciar maiúsculas, e vazia não filtra")
    void regraDaBusca() throws Exception {
        var m = massa();
        var dia = LocalDate.of(2026, 5, 5);
        lancar(m.pessoa(), "DESPESA", "100", dia, m.nubank(), m.mercado(), "Mercado do mês", true);
        lancar(m.pessoa(), "DESPESA", "40", dia, m.nubank(), m.moradia(), "Conta de luz", true);
        var periodo = "?inicio=2026-05-01&fim=2026-05-31";

        var mercado = listar(m.pessoa(), periodo + "&busca=mercado");
        assertThat(descricoes(mercado)).containsExactly("Mercado do mês");
        assertThat(listar(m.pessoa(), periodo + "&busca=" + codificar("  mercado  ")).toString()).isEqualTo(mercado.toString());
        assertThat(listar(m.pessoa(), periodo + "&busca=MERCADO").toString()).isEqualTo(mercado.toString());

        var semBusca = listar(m.pessoa(), periodo);
        assertThat(semBusca.path("totalElements").asLong()).isEqualTo(2);
        assertThat(listar(m.pessoa(), periodo + "&busca=" + codificar("   ")).toString()).isEqualTo(semBusca.toString());
        assertThat(listar(m.pessoa(), periodo + "&busca=").toString()).isEqualTo(semBusca.toString());
        assertThat(listar(m.pessoa(), periodo + "&busca=" + codificar("do mês")).path("totalElements").asLong()).isEqualTo(1);
    }

    @Test
    @DisplayName("MG-61 / TS-010 limite de 60 caracteres da busca vale sobre o texto enviado, antes de remover espaços")
    void limiteDaBuscaSobreOTextoEnviado() throws Exception {
        var m = massa();
        var periodo = "?inicio=2026-05-01&fim=2026-05-31";

        assertThat(api().requisicao("GET", LANCAMENTOS + periodo + "&busca=" + "m".repeat(60), m.pessoa().access(), null)
                .statusCode()).isEqualTo(200);
        for (var busca : List.of("m".repeat(61), "  " + "m".repeat(58) + "  ")) {
            var resposta = api().requisicao("GET", LANCAMENTOS + periodo + "&busca=" + codificar(busca),
                    m.pessoa().access(), null);
            assertThat(resposta.statusCode()).as("%d caracteres", busca.length()).isEqualTo(400);
            assertThat(erros(resposta)).contains("busca");
        }
    }

    @Test
    @DisplayName("MG-61 / TS-005 início depois do fim responde 400 no campo fim")
    void inicioDepoisDoFimResponde400() throws Exception {
        var m = massa();

        var resposta = api().requisicao("GET", LANCAMENTOS + "?inicio=2026-12-02&fim=2026-12-01", m.pessoa().access(), null);

        assertThat(resposta.statusCode()).isEqualTo(400);
        assertThat(erros(resposta)).contains("fim");
    }

    @Test
    @DisplayName("MG-61 / TS-006 lançamentos de outro usuário nunca aparecem")
    void isolamentoEntreUsuarios() throws Exception {
        var dona = massa();
        var outra = massa();
        var dia = LocalDate.of(2026, 8, 5);
        lancar(dona.pessoa(), "DESPESA", "10", dia, dona.nubank(), dona.mercado(), "Da dona", true);
        lancar(outra.pessoa(), "DESPESA", "20", dia, outra.nubank(), outra.mercado(), "Da outra", true);

        var periodo = "?inicio=2026-08-01&fim=2026-08-31";
        assertThat(descricoes(listar(dona.pessoa(), periodo))).containsExactly("Da dona");
        assertThat(descricoes(listar(outra.pessoa(), periodo))).containsExactly("Da outra");
        assertThat(listar(dona.pessoa(), periodo + "&busca=outra").path("totalElements").asLong()).isZero();
    }

    @Test
    @DisplayName("MG-61 parâmetros inválidos respondem 400 indicando o campo")
    void parametrosInvalidos() throws Exception {
        var m = massa();
        var casos = List.of(
                new String[] {"?page=-1", "page"}, new String[] {"?page=abc", "page"},
                new String[] {"?size=0", "size"}, new String[] {"?size=101", "size"},
                new String[] {"?sort=nome,asc", "sort"}, new String[] {"?tipo=OUTRO", "tipo"},
                new String[] {"?pago=talvez", "pago"}, new String[] {"?contaId=123", "contaId"},
                new String[] {"?categoriaId=xyz", "categoriaId"}, new String[] {"?inicio=2026-13-01", "inicio"},
                new String[] {"?fim=01/12/2026", "fim"}, new String[] {"?busca=" + "b".repeat(61), "busca"});
        for (var caso : casos) {
            var resposta = api().requisicao("GET", LANCAMENTOS + caso[0], m.pessoa().access(), null);
            assertThat(resposta.statusCode()).as(caso[0]).isEqualTo(400);
            assertThat(erros(resposta)).as(caso[0]).contains(caso[1]);
        }
        var tipoErrado = api().requisicao("GET", LANCAMENTOS + "?page=abc", m.pessoa().access(), null);
        assertThat(json.readTree(tipoErrado.body()).path("erros").path(0).path("mensagem").asString())
                .isEqualTo("tem tipo ou valor inválido");
        assertThat(api().requisicao("GET", LANCAMENTOS + "?busca=" + "b".repeat(60) + "&size=100&page=0",
                m.pessoa().access(), null).statusCode()).isEqualTo(200);
    }

    @Test
    @DisplayName("MG-61 sem token ou com token inválido responde 401")
    void exigeBearer() throws Exception {
        assertThat(api().requisicao("GET", LANCAMENTOS, null, null).statusCode()).isEqualTo(401);
        assertThat(api().requisicao("GET", LANCAMENTOS, "token-invalido", null).statusCode()).isEqualTo(401);
    }

    @Test
    @DisplayName("MG-61 Swagger publica listarLancamentos com os parâmetros do contrato")
    void swaggerPublicaListagem() throws Exception {
        var get = json.readTree(api().requisicao("GET", "/v3/api-docs", null, null).body())
                .path("paths").path(LANCAMENTOS).path("get");

        assertThat(get.path("operationId").asString()).isEqualTo("listarLancamentos");
        var nomes = new ArrayList<String>();
        get.path("parameters").forEach(parametro -> nomes.add(parametro.path("name").asString()));
        assertThat(nomes).contains("inicio", "fim", "contaId", "categoriaId", "tipo", "pago", "busca", "page", "size", "sort");
    }

    private JsonNode listar(Pessoa pessoa, String consulta) throws Exception {
        var resposta = api().requisicao("GET", LANCAMENTOS + consulta, pessoa.access(), null);
        assertThat(resposta.statusCode()).as(consulta).isEqualTo(200);
        return json.readTree(resposta.body());
    }

    private List<String> erros(HttpResponse<String> resposta) throws Exception {
        return api().camposComErro(resposta);
    }

    private static List<String> totais(JsonNode pagina) {
        var totais = pagina.path("totais");
        return List.of(totais.path("receitas").decimalValue().setScale(2).toPlainString(),
                totais.path("despesas").decimalValue().setScale(2).toPlainString(),
                totais.path("resultado").decimalValue().setScale(2).toPlainString());
    }

    /** Transferência gravada direto no banco, no formato da seção 5.2, até existir a API (MG-69). */
    private void transferir(Massa m, LocalDate dia, String valor) {
        var par = new org.bson.types.ObjectId();
        for (var lado : List.of(new String[] {"TRANSFERENCIA_SAIDA", m.nubank()}, new String[] {"TRANSFERENCIA_ENTRADA", m.inter()})) {
            mongo.insert(new org.bson.Document("usuarioId", m.pessoa().id())
                    .append("contaId", new org.bson.types.ObjectId(lado[1])).append("categoriaId", null)
                    .append("tipo", lado[0]).append("descricao", "Transferência")
                    .append("valor", new org.bson.types.Decimal128(new BigDecimal(valor))).append("data", dia.toString())
                    .append("pago", true).append("transferenciaId", par), "lancamentos");
        }
    }

    private static List<String> datas(JsonNode pagina) {
        return campo(pagina, "data");
    }

    private static List<String> descricoes(JsonNode pagina) {
        return campo(pagina, "descricao");
    }

    private static List<String> valores(JsonNode pagina) {
        var valores = new ArrayList<String>();
        pagina.path("content").forEach(item -> valores.add(item.path("valor").decimalValue().setScale(2).toPlainString()));
        return valores;
    }

    private static List<String> campo(JsonNode pagina, String nome) {
        var lista = new ArrayList<String>();
        pagina.path("content").forEach(item -> lista.add(item.path(nome).asString()));
        return lista;
    }

    private static String codificar(String texto) {
        return URLEncoder.encode(texto, StandardCharsets.UTF_8);
    }

    private void lancar(Pessoa pessoa, String tipo, String valor, LocalDate data, String conta, String categoria,
            String descricao, boolean pago) throws Exception {
        var resposta = api().requisicao("POST", LANCAMENTOS, pessoa.access(), """
                {"tipo":"%s","descricao":"%s","valor":%s,"data":"%s","contaId":"%s","categoriaId":"%s","pago":%s}
                """.formatted(tipo, descricao, new BigDecimal(valor).toPlainString(), data, conta, categoria, pago));
        assertThat(resposta.statusCode()).as(resposta.body()).isEqualTo(201);
    }

    private String conta(Pessoa pessoa, String nome) throws Exception {
        return api().criarConta(pessoa, nome, "0");
    }

    private String categoria(Pessoa pessoa, String tipo, String nome) throws Exception {
        return api().categoriaPadrao(pessoa, tipo, nome);
    }
}
