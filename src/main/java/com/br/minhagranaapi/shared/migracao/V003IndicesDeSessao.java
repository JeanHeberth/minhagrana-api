package com.br.minhagranaapi.shared.migracao;

import io.mongock.api.annotations.ChangeUnit;
import io.mongock.api.annotations.Execution;
import io.mongock.api.annotations.RollbackExecution;
import java.time.Duration;
import org.springframework.data.domain.Sort.Direction;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;

@ChangeUnit(id = "V003-indices-de-sessao", order = "003", author = "minhagrana", transactional = false)
public class V003IndicesDeSessao {

    private static final String INDICE_REVOGACAO = "sessao_por_usuario";
    private static final String INDICE_EXPIRACAO = "tentativas_email_expiracao";

    @Execution
    public void executar(MongoTemplate mongo) {
        mongo.indexOps("refresh_tokens").createIndex(new Index()
                .on("usuarioId", Direction.ASC).on("revogadoEm", Direction.ASC).named(INDICE_REVOGACAO));
        mongo.indexOps("tentativas_email_desconhecido").createIndex(new Index()
                .on("expiraEm", Direction.ASC).expire(Duration.ZERO).named(INDICE_EXPIRACAO));
    }

    @RollbackExecution
    public void desfazer(MongoTemplate mongo) {
        mongo.indexOps("refresh_tokens").dropIndex(INDICE_REVOGACAO);
        mongo.indexOps("tentativas_email_desconhecido").dropIndex(INDICE_EXPIRACAO);
    }
}
