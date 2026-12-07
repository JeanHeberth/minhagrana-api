package com.br.minhagranaapi.shared.migracao;

import io.mongock.api.annotations.ChangeUnit;
import io.mongock.api.annotations.Execution;
import io.mongock.api.annotations.RollbackExecution;
import java.time.Duration;
import java.util.List;
import org.springframework.data.domain.Sort.Direction;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;

/**
 * Índices e restrições da seção 5.2 do documento do projeto. Criação de índice não roda dentro
 * de transação, por isso esta migração não é transacional.
 */
@ChangeUnit(id = "V001-criar-indices", order = "001", author = "minhagrana", transactional = false)
public class V001CriarIndices {

    static final List<String> COLECOES = List.of("usuarios", "contas", "categorias", "lancamentos",
            "orcamentos", "refresh_tokens", "tokens_recuperacao");

    @Execution
    public void executar(MongoTemplate mongo) {
        mongo.indexOps("usuarios").createIndex(new Index().on("email", Direction.ASC).unique());

        mongo.indexOps("contas").createIndex(new Index()
                .on("usuarioId", Direction.ASC).on("nome", Direction.ASC).unique());

        mongo.indexOps("categorias").createIndex(new Index()
                .on("usuarioId", Direction.ASC).on("tipo", Direction.ASC).on("nome", Direction.ASC).unique());

        var lancamentos = mongo.indexOps("lancamentos");
        lancamentos.createIndex(new Index().on("usuarioId", Direction.ASC).on("data", Direction.DESC));
        lancamentos.createIndex(new Index().on("usuarioId", Direction.ASC).on("contaId", Direction.ASC));
        lancamentos.createIndex(new Index()
                .on("usuarioId", Direction.ASC).on("categoriaId", Direction.ASC).on("data", Direction.DESC));
        lancamentos.createIndex(new Index().on("transferenciaId", Direction.ASC));
        lancamentos.createIndex(new Index().on("parcelamento.id", Direction.ASC));

        mongo.indexOps("orcamentos").createIndex(new Index()
                .on("usuarioId", Direction.ASC).on("categoriaId", Direction.ASC).on("mes", Direction.ASC).unique());

        for (var colecao : List.of("refresh_tokens", "tokens_recuperacao")) {
            var indices = mongo.indexOps(colecao);
            indices.createIndex(new Index().on("tokenHash", Direction.ASC).unique());
            indices.createIndex(new Index().on("expiraEm", Direction.ASC).expire(Duration.ZERO));
        }
    }

    @RollbackExecution
    public void desfazer(MongoTemplate mongo) {
        COLECOES.forEach(colecao -> mongo.indexOps(colecao).dropAllIndexes());
    }
}
