package com.br.minhagranaapi.shared.migracao;

import io.mongock.api.annotations.ChangeUnit;
import io.mongock.api.annotations.Execution;
import io.mongock.api.annotations.RollbackExecution;
import java.util.List;
import java.util.Map;
import org.bson.Document;
import org.springframework.data.mongodb.core.MongoTemplate;

/** Valida os tipos persistidos da seção 5.2, incluindo a chave de posse usada na exclusão da conta. */
@ChangeUnit(id = "V004-validar-documentos", order = "004", author = "minhagrana", transactional = false)
public class V004ValidarDocumentos {

    private static final Map<String, Document> ESQUEMAS = Map.of(
            "usuarios", esquema(List.of("nome", "email", "senhaHash"), Map.of(
                    "nome", tipo("string"), "email", tipo("string"), "senhaHash", tipo("string"),
                    "tentativasLogin", tipo("int"), "bloqueadoAte", tipo("date", "null"),
                    "criadoEm", tipo("date"), "atualizadoEm", tipo("date"))),
            "contas", comDono(Map.of("nome", tipo("string"), "saldoInicial", tipo("decimal"))),
            "categorias", esquema(List.of("usuarioId"), Map.of("usuarioId", tipo("objectId", "null"),
                    "nome", tipo("string"), "tipo", tipo("string"), "ativa", tipo("bool"))),
            "lancamentos", comDono(Map.of("valor", tipo("decimal"), "data", tipo("string"),
                    "contaId", tipo("objectId"), "categoriaId", tipo("objectId", "null"))),
            "orcamentos", comDono(Map.of("mes", tipo("string"), "categoriaId", tipo("objectId"))),
            "refresh_tokens", esquemaToken(),
            "tokens_recuperacao", esquemaToken());

    @Execution
    public void executar(MongoTemplate mongo) {
        ESQUEMAS.forEach((colecao, novo) -> {
            var atual = validadorAtual(mongo, colecao);
            if (!atual.isEmpty() && !atual.equals(novo)) {
                throw new IllegalStateException("A coleção " + colecao + " já possui outro validador.");
            }
            if (atual.isEmpty()) {
                alterarValidador(mongo, colecao, novo);
            }
        });
    }

    @RollbackExecution
    public void desfazer(MongoTemplate mongo) {
        ESQUEMAS.forEach((colecao, esquema) -> {
            if (validadorAtual(mongo, colecao).equals(esquema)) {
                alterarValidador(mongo, colecao, new Document());
            }
        });
    }

    private static void alterarValidador(MongoTemplate mongo, String colecao, Document validador) {
        mongo.executeCommand(new Document("collMod", colecao).append("validator", validador)
                .append("validationLevel", "strict").append("validationAction", "error"));
    }

    private static Document validadorAtual(MongoTemplate mongo, String colecao) {
        var metadados = mongo.getDb().listCollections().filter(new Document("name", colecao)).first();
        if (metadados == null) {
            throw new IllegalStateException("Coleção esperada pela migração de esquemas: " + colecao);
        }
        return metadados.get("options", new Document()).get("validator", new Document());
    }

    private static Document esquemaToken() {
        return esquema(List.of("usuarioId", "tokenHash", "expiraEm"), Map.of("usuarioId", tipo("objectId"),
                "tokenHash", tipo("string"), "expiraEm", tipo("date")));
    }

    private static Document comDono(Map<String, Document> campos) {
        var propriedades = new Document("usuarioId", tipo("objectId"));
        propriedades.putAll(campos);
        return esquema(List.of("usuarioId"), propriedades);
    }

    private static Document esquema(List<String> obrigatorios, Map<String, ?> campos) {
        var propriedades = new Document("_id", tipo("objectId"));
        propriedades.putAll(campos);
        return new Document("$jsonSchema", new Document("bsonType", "object")
                .append("required", obrigatorios).append("properties", propriedades));
    }

    private static Document tipo(String tipo) {
        return new Document("bsonType", tipo);
    }

    private static Document tipo(String primeiro, String segundo) {
        return new Document("bsonType", List.of(primeiro, segundo));
    }
}
