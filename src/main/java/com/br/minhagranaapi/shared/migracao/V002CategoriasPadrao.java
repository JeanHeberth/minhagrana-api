package com.br.minhagranaapi.shared.migracao;

import io.mongock.api.annotations.ChangeUnit;
import io.mongock.api.annotations.Execution;
import io.mongock.api.annotations.RollbackExecution;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.bson.Document;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;

/** Categorias padrão da seção 5.4 (usuarioId nulo = padrão, visível para todos). */
@ChangeUnit(id = "V002-categorias-padrao", order = "002", author = "minhagrana")
public class V002CategoriasPadrao {

    static final List<String> DESPESAS = List.of("Alimentação", "Mercado", "Moradia", "Transporte", "Saúde",
            "Educação", "Lazer", "Compras", "Assinaturas", "Contas e serviços", "Impostos e taxas", "Outros");

    static final List<String> RECEITAS = List.of("Salário", "Freelance", "Investimentos", "Presente",
            "Reembolso", "Outros");

    @Execution
    public void executar(MongoTemplate mongo) {
        var agora = Instant.now();
        var categorias = new ArrayList<Document>();
        DESPESAS.forEach(nome -> categorias.add(categoria(nome, "DESPESA", agora)));
        RECEITAS.forEach(nome -> categorias.add(categoria(nome, "RECEITA", agora)));
        mongo.insert(categorias, "categorias");
    }

    @RollbackExecution
    public void desfazer(MongoTemplate mongo) {
        mongo.remove(Query.query(Criteria.where("usuarioId").isNull()), "categorias");
    }

    private static Document categoria(String nome, String tipo, Instant agora) {
        return new Document("usuarioId", null)
                .append("nome", nome)
                .append("tipo", tipo)
                .append("ativa", true)
                .append("criadoEm", agora)
                .append("atualizadoEm", agora);
    }
}
