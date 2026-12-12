package com.br.minhagranaapi.shared.erro;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.headers.Header;
import io.swagger.v3.oas.models.media.ArraySchema;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.stereotype.Component;

/**
 * Documenta toda resposta 4xx/5xx como Problem Details. Sem isso o springdoc usa o tipo de retorno do controller
 * como schema do erro. Só muda a documentação: quem monta as respostas é o {@link ManipuladorGlobalDeErros}.
 *
 * <p>Os exemplos são conferidos contra as respostas reais em ExemplosDeErroOpenApiIT.
 */
@Component
class ErrosNoOpenApi implements OpenApiCustomizer {

    private static final String SCHEMA = "#/components/schemas/Problema";
    private static final String ID_DE_EXEMPLO = "665f1c2a9b1e8a3d4c5b6a71";
    private static final String CAMPOS_INVALIDOS = "Um ou mais campos estão inválidos.";
    private static final String OBRIGATORIO = "é obrigatório";
    private static final String MAIOR_QUE_ZERO = "deve ser maior que zero";
    private static final String CORPO_ILEGIVEL = "O corpo da requisição não é um JSON válido.";
    private static final String CATEGORIA_NAO_ENCONTRADA = "Categoria não encontrada.";
    private static final String CATEGORIA_REPETIDA = "Já existe uma categoria com este nome neste tipo.";
    private static final String CONTA_NAO_ENCONTRADA = "Conta não encontrada.";
    private static final String CONTA_REPETIDA = "Já existe uma conta com este nome.";
    private static final String LANCAMENTO_NAO_ENCONTRADO = "Lançamento não encontrado.";
    private static final String ORCAMENTO_NAO_ENCONTRADO = "Orçamento não encontrado.";
    private static final String SENHA_ATUAL_INCORRETA = "Senha atual incorreta.";

    /** Parte do exemplo que muda de uma operação para outra. {@code campo} nulo: erro sem a lista erros. */
    private record Exemplo(String detalhe, String campo, String mensagem) {

        static Exemplo de(String detalhe) {
            return new Exemplo(detalhe, null, null);
        }

        static Exemplo doCampo(String campo, String mensagem) {
            return new Exemplo(CAMPOS_INVALIDOS, campo, mensagem);
        }
    }

    /** Chave "operationId status". Os status ausentes aqui usam o detalhe comum de {@link #detalheComum}. */
    private static final Map<String, Exemplo> EXEMPLOS = Map.ofEntries(
            Map.entry("cadastrar 400", Exemplo.doCampo("nome", OBRIGATORIO)),
            Map.entry("cadastrar 409", Exemplo.de("E-mail já cadastrado")),
            // LoginRequest usa a mensagem padrão do Bean Validation, no idioma pedido pelo cliente.
            Map.entry("login 400", Exemplo.doCampo("senha", "não deve estar em branco")),
            Map.entry("renovarSessao 400", Exemplo.de(CORPO_ILEGIVEL)),
            Map.entry("logout 400", Exemplo.de(CORPO_ILEGIVEL)),
            Map.entry("recuperarSenha 400", Exemplo.doCampo("email", OBRIGATORIO)),
            Map.entry("redefinirSenha 400", Exemplo.de("Link inválido ou expirado")),
            Map.entry("atualizarUsuario 400", Exemplo.doCampo("nome", OBRIGATORIO)),
            Map.entry("trocarSenha 400", Exemplo.de(SENHA_ATUAL_INCORRETA)),
            Map.entry("excluirUsuario 400", Exemplo.de(SENHA_ATUAL_INCORRETA)),
            Map.entry("criarConta 400", Exemplo.doCampo("nome", OBRIGATORIO)),
            Map.entry("criarConta 409", Exemplo.de(CONTA_REPETIDA)),
            Map.entry("detalharConta 404", Exemplo.de(CONTA_NAO_ENCONTRADA)),
            Map.entry("editarConta 400", Exemplo.doCampo("nome", OBRIGATORIO)),
            Map.entry("editarConta 404", Exemplo.de(CONTA_NAO_ENCONTRADA)),
            Map.entry("editarConta 409", Exemplo.de(CONTA_REPETIDA)),
            Map.entry("excluirConta 404", Exemplo.de(CONTA_NAO_ENCONTRADA)),
            Map.entry("excluirConta 409", Exemplo.de("A conta tem lançamentos e só pode ser arquivada.")),
            Map.entry("arquivarConta 404", Exemplo.de(CONTA_NAO_ENCONTRADA)),
            Map.entry("desarquivarConta 404", Exemplo.de(CONTA_NAO_ENCONTRADA)),
            Map.entry("criarCategoria 400", Exemplo.doCampo("nome", OBRIGATORIO)),
            Map.entry("criarCategoria 409", Exemplo.de(CATEGORIA_REPETIDA)),
            Map.entry("editarCategoria 400", Exemplo.doCampo("nome", OBRIGATORIO)),
            Map.entry("editarCategoria 404", Exemplo.de(CATEGORIA_NAO_ENCONTRADA)),
            Map.entry("editarCategoria 409", Exemplo.de(CATEGORIA_REPETIDA)),
            Map.entry("excluirCategoria 404", Exemplo.de(CATEGORIA_NAO_ENCONTRADA)),
            Map.entry("excluirCategoria 409", Exemplo.de("A categoria tem lançamentos e só pode ser desativada.")),
            Map.entry("desativarCategoria 404", Exemplo.de(CATEGORIA_NAO_ENCONTRADA)),
            Map.entry("ativarCategoria 404", Exemplo.de(CATEGORIA_NAO_ENCONTRADA)),
            Map.entry("listarLancamentos 400", Exemplo.doCampo("fim", "não pode ser anterior a inicio")),
            Map.entry("criarLancamento 400", Exemplo.doCampo("valor", MAIOR_QUE_ZERO)),
            Map.entry("criarLancamento 404", Exemplo.de(CONTA_NAO_ENCONTRADA)),
            Map.entry("criarLancamento 422", Exemplo.de("O tipo da categoria deve ser igual ao do lançamento.")),
            Map.entry("detalharLancamento 404", Exemplo.de(LANCAMENTO_NAO_ENCONTRADO)),
            Map.entry("editarLancamento 400", Exemplo.doCampo("valor", MAIOR_QUE_ZERO)),
            Map.entry("editarLancamento 404", Exemplo.de(LANCAMENTO_NAO_ENCONTRADO)),
            Map.entry("editarLancamento 422", Exemplo.de("Lados de transferência não são editados por aqui.")),
            Map.entry("excluirLancamento 400", Exemplo.doCampo("escopo", "tem tipo ou valor inválido")),
            Map.entry("excluirLancamento 404", Exemplo.de(LANCAMENTO_NAO_ENCONTRADO)),
            Map.entry("pagarLancamento 400", Exemplo.doCampo("data", "deve estar entre 2000-01-01 e hoje + 5 anos")),
            Map.entry("pagarLancamento 404", Exemplo.de(LANCAMENTO_NAO_ENCONTRADO)),
            Map.entry("criarTransferencia 400", Exemplo.doCampo("valor", MAIOR_QUE_ZERO)),
            Map.entry("criarTransferencia 404", Exemplo.de(CONTA_NAO_ENCONTRADA)),
            Map.entry("criarTransferencia 422",
                    Exemplo.de("A origem e o destino da transferência devem ser contas diferentes.")),
            Map.entry("excluirTransferencia 404", Exemplo.de("Transferência não encontrada.")),
            Map.entry("listarOrcamentos 400", Exemplo.doCampo("mes", "deve estar no formato AAAA-MM")),
            Map.entry("criarOrcamento 400", Exemplo.doCampo("valorLimite", MAIOR_QUE_ZERO)),
            Map.entry("criarOrcamento 404", Exemplo.de(CATEGORIA_NAO_ENCONTRADA)),
            Map.entry("criarOrcamento 409", Exemplo.de("Já existe um orçamento para esta categoria neste mês.")),
            Map.entry("criarOrcamento 422", Exemplo.de("Só categorias de despesa têm orçamento.")),
            Map.entry("copiarOrcamentos 400", Exemplo.doCampo("para", "deve ser diferente de de")),
            Map.entry("editarOrcamento 400", Exemplo.doCampo("valorLimite", MAIOR_QUE_ZERO)),
            Map.entry("editarOrcamento 404", Exemplo.de(ORCAMENTO_NAO_ENCONTRADO)),
            Map.entry("excluirOrcamento 404", Exemplo.de(ORCAMENTO_NAO_ENCONTRADO)),
            Map.entry("dashboard 400", Exemplo.doCampo("mes", "deve estar no formato AAAA-MM")),
            Map.entry("relatorioCategorias 400", Exemplo.doCampo("fim", "não pode ser anterior a inicio")),
            Map.entry("relatorioEvolucao 400", Exemplo.doCampo("meses", "deve ser 6 ou 12")),
            Map.entry("exportarCsv 400", Exemplo.doCampo("fim", "não pode ser anterior a inicio")));

    @Override
    public void customise(OpenAPI openApi) {
        openApi.getComponents()
                .addSchemas("CampoErro", campoErro())
                .addSchemas("Problema", problema());
        openApi.getPaths().forEach((caminho, item) -> item.readOperations().forEach(operacao ->
                operacao.getResponses().forEach((status, resposta) -> {
                    if (status.startsWith("4") || status.startsWith("5")) {
                        documentar(resposta, operacao.getOperationId(), Integer.parseInt(status), caminho);
                    }
                })));
    }

    private static void documentar(ApiResponse resposta, String operacao, int status, String caminho) {
        var media = new MediaType()
                .schema(new Schema<>().$ref(SCHEMA))
                .example(exemplo(operacao, status, caminho.replaceAll("\\{[^}]+}", ID_DE_EXEMPLO)));
        resposta.setContent(new Content().addMediaType(
                org.springframework.http.MediaType.APPLICATION_PROBLEM_JSON_VALUE, media));
        if (status == 429) {
            resposta.addHeaderObject("Retry-After",
                    new Header().schema(new IntegerSchema()).description("Segundos até liberar."));
        }
    }

    private static Map<String, Object> exemplo(String operacao, int status, String instancia) {
        var tipo = Arrays.stream(TipoDeErro.values())
                .filter(candidato -> candidato.status().value() == status)
                .findFirst()
                .orElse(TipoDeErro.ERRO_INTERNO);
        var dados = EXEMPLOS.getOrDefault(operacao + " " + status, Exemplo.de(detalheComum(tipo)));
        var exemplo = new LinkedHashMap<String, Object>();
        exemplo.put("type", tipo.tipo().toString());
        exemplo.put("title", tipo.titulo());
        exemplo.put("status", status);
        exemplo.put("detail", dados.detalhe());
        exemplo.put("instance", instancia);
        if (dados.campo() != null) {
            exemplo.put("erros", List.of(Map.of("campo", dados.campo(), "mensagem", dados.mensagem())));
        }
        return exemplo;
    }

    private static String detalheComum(TipoDeErro tipo) {
        return switch (tipo) {
            case NAO_AUTENTICADO -> new CredencialInvalidaException().getMessage();
            case MUITAS_TENTATIVAS -> new LoginBloqueadoException(0).getMessage();
            case OPERACAO_NAO_PERMITIDA -> "Categorias padrão não podem ser alteradas.";
            default -> tipo.titulo();
        };
    }

    private static Schema<?> campoErro() {
        return new ObjectSchema()
                .addProperty("campo", new StringSchema())
                .addProperty("mensagem", new StringSchema())
                .required(List.of("campo", "mensagem"));
    }

    private static Schema<?> problema() {
        return new ObjectSchema()
                .description("Erro no formato Problem Details (RFC 9457).")
                .addProperty("type", new StringSchema().format("uri"))
                .addProperty("title", new StringSchema())
                .addProperty("status", new IntegerSchema())
                .addProperty("detail", new StringSchema())
                .addProperty("instance", new StringSchema())
                .addProperty("erros", new ArraySchema()
                        .items(new Schema<>().$ref("#/components/schemas/CampoErro"))
                        .description("Presente em erros de validação (400)."))
                .required(List.of("type", "title", "status"));
    }
}
