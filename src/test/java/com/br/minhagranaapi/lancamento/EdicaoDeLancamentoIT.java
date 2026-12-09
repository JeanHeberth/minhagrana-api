package com.br.minhagranaapi.lancamento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;

import com.br.minhagranaapi.ClienteDaApi;
import com.br.minhagranaapi.ClienteDaApi.Pessoa;
import com.br.minhagranaapi.TestcontainersConfiguration;
import com.br.minhagranaapi.lancamento.repository.LancamentoRepository;
import java.math.BigDecimal;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import org.bson.Document;
import org.bson.types.Decimal128;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.mockito.Mockito;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import tools.jackson.databind.json.JsonMapper;

/** HU-12 Editar e excluir lançamento (MG-65). Os nomes citam os cenários do card de teste MG-66. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class EdicaoDeLancamentoIT {

    private static final String LANCAMENTOS = "/api/v1/lancamentos";

    private final JsonMapper json = new JsonMapper();

    @LocalServerPort
    private int porta;

    @Autowired
    private MongoTemplate mongo;

    @MockitoSpyBean
    private LancamentoRepository lancamentos;

    private ClienteDaApi api() {
        return new ClienteDaApi(porta);
    }

    private record Cenario(Pessoa pessoa, String nubank, String inter, String mercado, String salario, String lancamento) {
    }

    /** Duas contas com saldo inicial 1000 e uma despesa paga de 100 no Nubank. */
    private Cenario cenario() throws Exception {
        var pessoa = api().cadastrarEEntrar();
        var nubank = conta(pessoa, "Nubank");
        var inter = conta(pessoa, "Inter");
        var mercado = categoria(pessoa, "DESPESA", "Mercado");
        var salario = categoria(pessoa, "RECEITA", "Salário");
        var criacao = api().requisicao("POST", LANCAMENTOS, pessoa.access(), """
                {"tipo":"DESPESA","descricao":"Mercado","valor":100,"data":"2026-12-01","contaId":"%s","categoriaId":"%s"}
                """.formatted(nubank, mercado));
        assertThat(criacao.statusCode()).isEqualTo(201);
        return new Cenario(pessoa, nubank, inter, mercado, salario, json.readTree(criacao.body()).path("id").asString());
    }

    private static String corpo(String valor, String data, String conta, String categoria) {
        return """
                {"descricao":"  Feira  ","valor":%s,"data":"%s","contaId":"%s","categoriaId":"%s"}
                """.formatted(valor, data, conta, categoria);
    }

    @Test
    @DisplayName("MG-65 / TS-001 editar o valor responde 200 e recalcula o saldo")
    void editarValorRecalculaOSaldo() throws Exception {
        var c = cenario();
        assertThat(saldo(c.pessoa(), c.nubank())).isEqualByComparingTo("900.00");

        var resposta = editar(c, corpo("250.5", "2026-12-05", c.nubank(), c.mercado()));

        assertThat(resposta.statusCode()).isEqualTo(200);
        var editado = json.readTree(resposta.body());
        assertThat(editado.path("id").asString()).isEqualTo(c.lancamento());
        assertThat(editado.path("tipo").asString()).isEqualTo("DESPESA");
        assertThat(editado.path("descricao").asString()).isEqualTo("Feira");
        assertThat(editado.path("valor").decimalValue()).isEqualByComparingTo("250.50");
        assertThat(editado.path("data").asString()).isEqualTo("2026-12-05");
        assertThat(editado.path("conta").path("nome").asString()).isEqualTo("Nubank");
        assertThat(editado.path("categoria").path("nome").asString()).isEqualTo("Mercado");
        assertThat(saldo(c.pessoa(), c.nubank())).isEqualByComparingTo("749.50");
    }

    @Test
    @DisplayName("MG-65 / TS-002 trocar de conta recalcula os saldos das duas contas")
    void trocarDeContaRecalculaAsDuasContas() throws Exception {
        var c = cenario();

        var resposta = editar(c, corpo("100", "2026-12-01", c.inter(), c.mercado()));

        assertThat(resposta.statusCode()).isEqualTo(200);
        assertThat(json.readTree(resposta.body()).path("conta").path("id").asString()).isEqualTo(c.inter());
        assertThat(saldo(c.pessoa(), c.nubank())).isEqualByComparingTo("1000.00");
        assertThat(saldo(c.pessoa(), c.inter())).isEqualByComparingTo("900.00");
    }

    @Test
    @DisplayName("MG-65 / TS-003 excluir responde 204 e ajusta o saldo")
    void excluirAjustaOSaldo() throws Exception {
        var c = cenario();

        var resposta = api().requisicao("DELETE", LANCAMENTOS + "/" + c.lancamento(), c.pessoa().access(), null);

        assertThat(resposta.statusCode()).isEqualTo(204);
        assertThat(saldo(c.pessoa(), c.nubank())).isEqualByComparingTo("1000.00");
        assertThat(api().requisicao("DELETE", LANCAMENTOS + "/" + c.lancamento(), c.pessoa().access(), null).statusCode())
                .isEqualTo(404);
        var lista = json.readTree(api().requisicao("GET", LANCAMENTOS + "?inicio=2026-12-01&fim=2026-12-31",
                c.pessoa().access(), null).body());
        assertThat(lista.path("totalElements").asLong()).isZero();
    }

    @Test
    @DisplayName("MG-65 / TS-004 lançamento, conta ou categoria de outro usuário respondem 404 (RN05)")
    void outroUsuarioResponde404() throws Exception {
        var dona = cenario();
        var intrusa = cenario();
        var caminho = LANCAMENTOS + "/" + dona.lancamento();

        var respostas = new ArrayList<HttpResponse<String>>();
        respostas.add(api().requisicao("PUT", caminho, intrusa.pessoa().access(),
                corpo("1", "2026-12-01", intrusa.nubank(), intrusa.mercado())));
        respostas.add(api().requisicao("PUT", caminho, intrusa.pessoa().access(), "{\"descricao\":\"\"}"));
        respostas.add(api().requisicao("DELETE", caminho, intrusa.pessoa().access(), null));
        respostas.add(api().requisicao("PUT", LANCAMENTOS + "/" + intrusa.lancamento(), intrusa.pessoa().access(),
                corpo("1", "2026-12-01", dona.nubank(), intrusa.mercado())));
        var personalizada = json.readTree(api().requisicao("POST", "/api/v1/categorias", dona.pessoa().access(),
                "{\"nome\":\"Pets\",\"tipo\":\"DESPESA\"}").body()).path("id").asString();
        respostas.add(api().requisicao("PUT", LANCAMENTOS + "/" + intrusa.lancamento(), intrusa.pessoa().access(),
                corpo("1", "2026-12-01", intrusa.nubank(), personalizada)));
        respostas.add(api().requisicao("PUT", LANCAMENTOS + "/nao-e-um-id", intrusa.pessoa().access(),
                corpo("1", "2026-12-01", intrusa.nubank(), intrusa.mercado())));
        respostas.add(api().requisicao("DELETE", LANCAMENTOS + "/" + new ObjectId().toHexString(),
                intrusa.pessoa().access(), null));
        for (var resposta : respostas) {
            assertThat(resposta.statusCode()).as(resposta.request().method() + " " + resposta.request().uri())
                    .isEqualTo(404);
            assertThat(json.readTree(resposta.body()).path("type").asString())
                    .isEqualTo("https://minhagrana.dev/erros/não-encontrado");
        }
        assertThat(saldo(dona.pessoa(), dona.nubank())).isEqualByComparingTo("900.00");
        assertThat(saldo(intrusa.pessoa(), intrusa.nubank())).isEqualByComparingTo("900.00");
    }

    @Test
    @DisplayName("MG-65 / TS-005 payload inválido responde 400 com o campo correto")
    void payloadInvalido() throws Exception {
        var c = cenario();
        var casos = List.of(
                new String[] {"{\"valor\":1,\"data\":\"2026-12-01\",\"contaId\":\"%1$s\",\"categoriaId\":\"%2$s\"}", "descricao"},
                new String[] {"{\"descricao\":\" \",\"valor\":1,\"data\":\"2026-12-01\",\"contaId\":\"%1$s\",\"categoriaId\":\"%2$s\"}", "descricao"},
                new String[] {"{\"descricao\":\"" + "d".repeat(121) + "\",\"valor\":1,\"data\":\"2026-12-01\",\"contaId\":\"%1$s\",\"categoriaId\":\"%2$s\"}", "descricao"},
                new String[] {"{\"descricao\":\"A\",\"data\":\"2026-12-01\",\"contaId\":\"%1$s\",\"categoriaId\":\"%2$s\"}", "valor"},
                new String[] {"{\"descricao\":\"A\",\"valor\":0,\"data\":\"2026-12-01\",\"contaId\":\"%1$s\",\"categoriaId\":\"%2$s\"}", "valor"},
                new String[] {"{\"descricao\":\"A\",\"valor\":0.001,\"data\":\"2026-12-01\",\"contaId\":\"%1$s\",\"categoriaId\":\"%2$s\"}", "valor"},
                new String[] {"{\"descricao\":\"A\",\"valor\":1000000000,\"data\":\"2026-12-01\",\"contaId\":\"%1$s\",\"categoriaId\":\"%2$s\"}", "valor"},
                new String[] {"{\"descricao\":\"A\",\"valor\":1,\"contaId\":\"%1$s\",\"categoriaId\":\"%2$s\"}", "data"},
                new String[] {"{\"descricao\":\"A\",\"valor\":1,\"data\":\"1999-12-31\",\"contaId\":\"%1$s\",\"categoriaId\":\"%2$s\"}", "data"},
                new String[] {"{\"descricao\":\"A\",\"valor\":1,\"data\":\"2026-12-01\",\"categoriaId\":\"%2$s\"}", "contaId"},
                new String[] {"{\"descricao\":\"A\",\"valor\":1,\"data\":\"2026-12-01\",\"contaId\":\"xyz\",\"categoriaId\":\"%2$s\"}", "contaId"},
                new String[] {"{\"descricao\":\"A\",\"valor\":1,\"data\":\"2026-12-01\",\"contaId\":\"%1$s\"}", "categoriaId"});
        for (var caso : casos) {
            var corpo = caso[0].formatted(c.nubank(), c.mercado());
            var resposta = editar(c, corpo);
            assertThat(resposta.statusCode()).as(corpo).isEqualTo(400);
            assertThat(erros(resposta)).as(corpo).contains(caso[1]);
        }
        assertThat(saldo(c.pessoa(), c.nubank())).isEqualByComparingTo("900.00");
        assertThat(editar(c, corpo("999999999.99", "2000-01-01", c.nubank(), c.mercado())).statusCode()).isEqualTo(200);
    }

    @Test
    @DisplayName("MG-65 categoria de tipo diferente do lançamento responde 422 (RN09)")
    void categoriaDeOutroTipoResponde422() throws Exception {
        var c = cenario();

        var resposta = editar(c, corpo("100", "2026-12-01", c.nubank(), c.salario()));

        assertThat(resposta.statusCode()).isEqualTo(422);
        assertThat(json.readTree(resposta.body()).path("detail").asString())
                .isEqualTo("O tipo da categoria deve ser igual ao do lançamento.");
    }

    @Test
    @DisplayName("MG-65 / TS-006 GET do lançamento responde 200; de outro usuário ou inexistente 404 (D1)")
    void detalharLancamento() throws Exception {
        var dona = cenario();
        var intrusa = cenario();

        var resposta = api().requisicao("GET", LANCAMENTOS + "/" + dona.lancamento(), dona.pessoa().access(), null);

        assertThat(resposta.statusCode()).isEqualTo(200);
        var detalhe = json.readTree(resposta.body());
        assertThat(detalhe.path("id").asString()).isEqualTo(dona.lancamento());
        assertThat(detalhe.path("tipo").asString()).isEqualTo("DESPESA");
        assertThat(detalhe.path("descricao").asString()).isEqualTo("Mercado");
        assertThat(detalhe.path("valor").decimalValue()).isEqualByComparingTo("100.00");
        assertThat(detalhe.path("data").asString()).isEqualTo("2026-12-01");
        assertThat(detalhe.path("pago").asBoolean()).isTrue();
        assertThat(detalhe.path("conta").path("nome").asString()).isEqualTo("Nubank");
        assertThat(detalhe.path("categoria").path("nome").asString()).isEqualTo("Mercado");
        assertThat(detalhe.has("usuarioId")).isFalse();

        for (var id : List.of(dona.lancamento(), new ObjectId().toHexString(), "nao-e-um-id")) {
            var outra = api().requisicao("GET", LANCAMENTOS + "/" + id, intrusa.pessoa().access(), null);
            assertThat(outra.statusCode()).as(id).isEqualTo(404);
        }
    }

    @Test
    @DisplayName("MG-65 / TS-007 lado de transferência não é editado pelo PUT: 422 e nada muda (D5)")
    void ladoDeTransferenciaResponde422() throws Exception {
        var c = cenario();
        var saida = new ObjectId();
        mongo.insert(new Document("_id", saida).append("usuarioId", c.pessoa().id())
                .append("contaId", new ObjectId(c.nubank())).append("categoriaId", null)
                .append("tipo", "TRANSFERENCIA_SAIDA").append("descricao", "Transferência")
                .append("valor", new Decimal128(new BigDecimal("50.00"))).append("data", "2026-12-02")
                .append("pago", true).append("transferenciaId", new ObjectId()), "lancamentos");
        assertThat(saldo(c.pessoa(), c.nubank())).isEqualByComparingTo("850.00");

        var resposta = api().requisicao("PUT", LANCAMENTOS + "/" + saida.toHexString(), c.pessoa().access(),
                corpo("1", "2026-12-02", c.nubank(), c.mercado()));

        assertThat(resposta.statusCode()).isEqualTo(422);
        assertThat(json.readTree(resposta.body()).path("detail").asString())
                .isEqualTo("Lados de transferência não são editados por aqui.");
        assertThat(saldo(c.pessoa(), c.nubank())).isEqualByComparingTo("850.00");
    }

    @Test
    @DisplayName("MG-65 / TS-008 escopo válido num lançamento sem parcelas exclui só ele; fora do enum 400 (D6)")
    void escopoDaExclusao() throws Exception {
        var c = cenario();
        var outro = json.readTree(api().requisicao("POST", LANCAMENTOS, c.pessoa().access(), """
                {"tipo":"DESPESA","descricao":"Outro","valor":10,"data":"2026-12-02","contaId":"%s","categoriaId":"%s"}
                """.formatted(c.nubank(), c.mercado())).body()).path("id").asString();

        var invalido = api().requisicao("DELETE", LANCAMENTOS + "/" + c.lancamento() + "?escopo=QUALQUER",
                c.pessoa().access(), null);
        assertThat(invalido.statusCode()).isEqualTo(400);
        assertThat(erros(invalido)).contains("escopo");
        assertThat(saldo(c.pessoa(), c.nubank())).isEqualByComparingTo("890.00");

        assertThat(api().requisicao("DELETE", LANCAMENTOS + "/" + c.lancamento() + "?escopo=FUTURAS", c.pessoa().access(),
                null).statusCode()).isEqualTo(204);
        assertThat(saldo(c.pessoa(), c.nubank())).isEqualByComparingTo("990.00");
        assertThat(api().requisicao("DELETE", LANCAMENTOS + "/" + outro + "?escopo=TODAS", c.pessoa().access(), null)
                .statusCode()).isEqualTo(204);
        assertThat(saldo(c.pessoa(), c.nubank())).isEqualByComparingTo("1000.00");
    }

    /** Transferência de 70 do Nubank para o Inter, gravada direto no banco até existir o MG-69. Devolve os dois ids. */
    private String[] transferir(Cenario c, Pessoa dona, String saida, String entrada) {
        var par = new ObjectId();
        var lados = new String[2];
        var dados = List.of(new String[] {"TRANSFERENCIA_SAIDA", saida}, new String[] {"TRANSFERENCIA_ENTRADA", entrada});
        for (int i = 0; i < 2; i++) {
            var id = new ObjectId();
            lados[i] = id.toHexString();
            mongo.insert(new Document("_id", id).append("usuarioId", dona.id())
                    .append("contaId", new ObjectId(dados.get(i)[1])).append("categoriaId", null)
                    .append("tipo", dados.get(i)[0]).append("descricao", "Transferência")
                    .append("valor", new Decimal128(new BigDecimal("70.00"))).append("data", "2026-12-04")
                    .append("pago", true).append("transferenciaId", par), "lancamentos");
        }
        return lados;
    }

    @Test
    @DisplayName("MG-65 / TS-012 excluir um lado de transferência exclui os dois e recalcula os saldos (D7)")
    void excluirUmLadoExcluiOPar() throws Exception {
        for (int alvo = 0; alvo < 2; alvo++) {
            var c = cenario();
            var lados = transferir(c, c.pessoa(), c.nubank(), c.inter());
            assertThat(saldo(c.pessoa(), c.nubank())).isEqualByComparingTo("830.00");
            assertThat(saldo(c.pessoa(), c.inter())).isEqualByComparingTo("1070.00");

            var resposta = api().requisicao("DELETE", LANCAMENTOS + "/" + lados[alvo], c.pessoa().access(), null);

            assertThat(resposta.statusCode()).as("lado %d", alvo).isEqualTo(204);
            for (var lado : lados) {
                assertThat(api().requisicao("GET", LANCAMENTOS + "/" + lado, c.pessoa().access(), null).statusCode())
                        .isEqualTo(404);
            }
            assertThat(saldo(c.pessoa(), c.nubank())).isEqualByComparingTo("900.00");
            assertThat(saldo(c.pessoa(), c.inter())).isEqualByComparingTo("1000.00");
            assertThat(api().requisicao("GET", LANCAMENTOS + "/" + c.lancamento(), c.pessoa().access(), null)
                    .statusCode()).as("o lançamento comum da conta não é afetado").isEqualTo(200);
        }
    }

    @Test
    @DisplayName("MG-65 / TS-012 lado de transferência de outro usuário responde 404 e nada é excluído (D7)")
    void ladoDeOutroUsuarioNaoExcluiNada() throws Exception {
        var dona = cenario();
        var intrusa = cenario();
        var lados = transferir(dona, dona.pessoa(), dona.nubank(), dona.inter());

        for (var lado : lados) {
            assertThat(api().requisicao("DELETE", LANCAMENTOS + "/" + lado, intrusa.pessoa().access(), null).statusCode())
                    .isEqualTo(404);
        }

        for (var lado : lados) {
            assertThat(api().requisicao("GET", LANCAMENTOS + "/" + lado, dona.pessoa().access(), null).statusCode())
                    .isEqualTo(200);
        }
        assertThat(saldo(dona.pessoa(), dona.nubank())).isEqualByComparingTo("830.00");
        assertThat(saldo(dona.pessoa(), dona.inter())).isEqualByComparingTo("1070.00");
    }

    @Test
    @DisplayName("MG-65 / TS-012 se a exclusão do par falhar, nenhum dos dois lados é excluído (D7)")
    void falhaNaExclusaoDoParNaoExcluiNenhum() throws Exception {
        var c = cenario();
        var lados = transferir(c, c.pessoa(), c.nubank(), c.inter());
        doAnswer(chamada -> {
            chamada.callRealMethod();
            throw new IllegalStateException("Falha simulada antes do commit.");
        }).when(lancamentos).removerPar(any(), any());

        var resposta = api().requisicao("DELETE", LANCAMENTOS + "/" + lados[0], c.pessoa().access(), null);

        assertThat(resposta.statusCode()).isEqualTo(500);
        Mockito.reset(lancamentos);
        for (var lado : lados) {
            assertThat(api().requisicao("GET", LANCAMENTOS + "/" + lado, c.pessoa().access(), null).statusCode())
                    .isEqualTo(200);
        }
        assertThat(saldo(c.pessoa(), c.nubank())).isEqualByComparingTo("830.00");
        assertThat(saldo(c.pessoa(), c.inter())).isEqualByComparingTo("1070.00");
    }

    @Test
    @DisplayName("MG-65 / TS-009 mover para conta arquivada 422; editar na mesma conta arquivada 200 (D2)")
    void contaArquivadaNaEdicao() throws Exception {
        var c = cenario();
        arquivar(c.pessoa(), c.inter());

        var mover = editar(c, corpo("100", "2026-12-01", c.inter(), c.mercado()));
        assertThat(mover.statusCode()).isEqualTo(422);
        assertThat(json.readTree(mover.body()).path("detail").asString())
                .isEqualTo("A conta está arquivada e não aceita lançamentos.");
        assertThat(saldo(c.pessoa(), c.nubank())).isEqualByComparingTo("900.00");
        assertThat(saldo(c.pessoa(), c.inter())).isEqualByComparingTo("1000.00");

        arquivar(c.pessoa(), c.nubank());
        var mesmaConta = editar(c, corpo("40", "2026-12-01", c.nubank(), c.mercado()));
        assertThat(mesmaConta.statusCode()).isEqualTo(200);
        assertThat(saldo(c.pessoa(), c.nubank())).isEqualByComparingTo("960.00");
    }

    @Test
    @DisplayName("MG-65 / TS-010 trocar para categoria desativada 422; manter a já desativada 200 (D3)")
    void categoriaDesativadaNaEdicao() throws Exception {
        var c = cenario();
        var pets = json.readTree(api().requisicao("POST", "/api/v1/categorias", c.pessoa().access(),
                "{\"nome\":\"Pets\",\"tipo\":\"DESPESA\"}").body()).path("id").asString();
        desativar(c.pessoa(), pets);

        var trocar = editar(c, corpo("100", "2026-12-01", c.nubank(), pets));
        assertThat(trocar.statusCode()).isEqualTo(422);
        assertThat(json.readTree(trocar.body()).path("detail").asString())
                .isEqualTo("A categoria está desativada e não aceita lançamentos.");

        ativar(c.pessoa(), pets);
        assertThat(editar(c, corpo("100", "2026-12-01", c.nubank(), pets)).statusCode()).isEqualTo(200);
        desativar(c.pessoa(), pets);
        var manter = editar(c, corpo("70", "2026-12-01", c.nubank(), pets));
        assertThat(manter.statusCode()).isEqualTo(200);
        assertThat(json.readTree(manter.body()).path("categoria").path("id").asString()).isEqualTo(pets);
    }

    @Test
    @DisplayName("MG-65 / TS-011 pago e observacao ausentes mantêm o valor; observacao null limpa (D4)")
    void pagoEObservacaoNaEdicao() throws Exception {
        var c = cenario();
        var pendente = json.readTree(api().requisicao("POST", LANCAMENTOS, c.pessoa().access(), """
                {"tipo":"DESPESA","descricao":"Luz","valor":80,"data":"2026-12-03","contaId":"%s","categoriaId":"%s",
                 "pago":false,"observacao":"x"}
                """.formatted(c.nubank(), c.mercado())).body()).path("id").asString();
        var caminho = LANCAMENTOS + "/" + pendente;

        var semCampos = json.readTree(api().requisicao("PUT", caminho, c.pessoa().access(),
                corpo("90", "2026-12-03", c.nubank(), c.mercado())).body());
        assertThat(semCampos.path("pago").asBoolean()).isFalse();
        assertThat(semCampos.path("observacao").asString()).isEqualTo("x");
        assertThat(saldo(c.pessoa(), c.nubank())).isEqualByComparingTo("900.00");

        var limpa = api().requisicao("PUT", caminho, c.pessoa().access(), """
                {"descricao":"Luz","valor":90,"data":"2026-12-03","contaId":"%s","categoriaId":"%s","observacao":null}
                """.formatted(c.nubank(), c.mercado()));
        assertThat(limpa.statusCode()).isEqualTo(200);
        assertThat(json.readTree(limpa.body()).path("observacao").isNull()).isTrue();
        assertThat(json.readTree(limpa.body()).path("pago").asBoolean()).isFalse();

        var paga = json.readTree(api().requisicao("PUT", caminho, c.pessoa().access(), """
                {"descricao":"Luz","valor":90,"data":"2026-12-03","contaId":"%s","categoriaId":"%s","pago":true,
                 "observacao":"paga"}
                """.formatted(c.nubank(), c.mercado())).body());
        assertThat(paga.path("pago").asBoolean()).isTrue();
        assertThat(paga.path("observacao").asString()).isEqualTo("paga");
        assertThat(saldo(c.pessoa(), c.nubank())).isEqualByComparingTo("810.00");

        var longa = api().requisicao("PUT", caminho, c.pessoa().access(), """
                {"descricao":"Luz","valor":90,"data":"2026-12-03","contaId":"%s","categoriaId":"%s","observacao":"%s"}
                """.formatted(c.nubank(), c.mercado(), "o".repeat(501)));
        assertThat(longa.statusCode()).isEqualTo(400);
        assertThat(erros(longa)).contains("observacao");

        var esquema = json.readTree(api().requisicao("GET", "/v3/api-docs", null, null).body())
                .path("components").path("schemas").path("LancamentoUpdateRequest").path("properties");
        assertThat(esquema.path("pago").path("description").asString()).contains("Ausente mantém o valor atual");
        assertThat(esquema.path("observacao").path("description").asString()).contains("null limpa o campo");
    }

    @Test
    @DisplayName("MG-65 sem token ou com token inválido responde 401")
    void exigeBearer() throws Exception {
        var id = new ObjectId().toHexString();
        for (var token : new String[] {null, "token-invalido"}) {
            assertThat(api().requisicao("PUT", LANCAMENTOS + "/" + id, token, "{}").statusCode()).isEqualTo(401);
            assertThat(api().requisicao("DELETE", LANCAMENTOS + "/" + id, token, null).statusCode()).isEqualTo(401);
        }
    }

    @Test
    @DisplayName("MG-65 Swagger publica detalharLancamento, editarLancamento e excluirLancamento")
    void swaggerPublicaOperacoes() throws Exception {
        var caminho = json.readTree(api().requisicao("GET", "/v3/api-docs", null, null).body())
                .path("paths").path(LANCAMENTOS + "/{id}");

        assertThat(caminho.path("put").path("operationId").asString()).isEqualTo("editarLancamento");
        assertThat(caminho.path("delete").path("operationId").asString()).isEqualTo("excluirLancamento");
        assertThat(caminho.path("get").path("operationId").asString()).isEqualTo("detalharLancamento");
    }

    private void arquivar(Pessoa pessoa, String conta) throws Exception {
        assertThat(api().requisicao("PATCH", "/api/v1/contas/" + conta + "/arquivar", pessoa.access(), null).statusCode())
                .isEqualTo(204);
    }

    private void desativar(Pessoa pessoa, String categoria) throws Exception {
        assertThat(api().requisicao("PATCH", "/api/v1/categorias/" + categoria + "/desativar", pessoa.access(), null)
                .statusCode()).isEqualTo(204);
    }

    private void ativar(Pessoa pessoa, String categoria) throws Exception {
        assertThat(api().requisicao("PATCH", "/api/v1/categorias/" + categoria + "/ativar", pessoa.access(), null)
                .statusCode()).isEqualTo(204);
    }

    private HttpResponse<String> editar(Cenario c, String corpo) throws Exception {
        return api().requisicao("PUT", LANCAMENTOS + "/" + c.lancamento(), c.pessoa().access(), corpo);
    }

    private List<String> erros(HttpResponse<String> resposta) throws Exception {
        return api().camposComErro(resposta);
    }

    private BigDecimal saldo(Pessoa pessoa, String conta) throws Exception {
        var resposta = api().requisicao("GET", "/api/v1/contas/" + conta, pessoa.access(), null);
        assertThat(resposta.statusCode()).isEqualTo(200);
        return json.readTree(resposta.body()).path("saldoAtual").decimalValue();
    }

    private String conta(Pessoa pessoa, String nome) throws Exception {
        return api().criarConta(pessoa, nome, "1000");
    }

    private String categoria(Pessoa pessoa, String tipo, String nome) throws Exception {
        return api().categoriaPadrao(pessoa, tipo, nome);
    }
}
