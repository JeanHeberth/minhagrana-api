package com.br.minhagranaapi.shared.migracao;

import io.mongock.api.annotations.ChangeUnit;
import io.mongock.api.annotations.Execution;
import io.mongock.api.annotations.RollbackExecution;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;

/**
 * Ícone (Material Symbols) e cor #RRGGBB das categorias padrão (decisão D1 do MG-135). Atualiza também as
 * categorias já gravadas pela V002, sem tocar nas personalizadas.
 */
@ChangeUnit(id = "V005-icone-e-cor-das-categorias-padrao", order = "005", author = "minhagrana")
public class V005IconeECorDasCategoriasPadrao {

    private record Aparencia(String icone, String cor) {
    }

    private static final Map<String, Aparencia> DESPESAS = new LinkedHashMap<>();
    private static final Map<String, Aparencia> RECEITAS = new LinkedHashMap<>();

    static {
        DESPESAS.put("Alimentação", new Aparencia("restaurant", "#E65100"));
        DESPESAS.put("Mercado", new Aparencia("shopping_cart", "#D98A00"));
        DESPESAS.put("Moradia", new Aparencia("home", "#6D4C41"));
        DESPESAS.put("Transporte", new Aparencia("directions_car", "#1565C0"));
        DESPESAS.put("Saúde", new Aparencia("health_and_safety", "#00838F"));
        DESPESAS.put("Educação", new Aparencia("school", "#5E35B1"));
        DESPESAS.put("Lazer", new Aparencia("sports_esports", "#AD1457"));
        DESPESAS.put("Compras", new Aparencia("shopping_bag", "#37474F"));
        DESPESAS.put("Assinaturas", new Aparencia("subscriptions", "#3949AB"));
        DESPESAS.put("Contas e serviços", new Aparencia("receipt_long", "#0277BD"));
        DESPESAS.put("Impostos e taxas", new Aparencia("account_balance", "#827717"));
        DESPESAS.put("Outros", new Aparencia("more_horiz", "#757575"));
        RECEITAS.put("Salário", new Aparencia("payments", "#00695C"));
        RECEITAS.put("Freelance", new Aparencia("work", "#0097A7"));
        RECEITAS.put("Investimentos", new Aparencia("trending_up", "#33691E"));
        RECEITAS.put("Presente", new Aparencia("redeem", "#C2185B"));
        RECEITAS.put("Reembolso", new Aparencia("assignment_return", "#6A1B9A"));
        RECEITAS.put("Outros", new Aparencia("more_horiz", "#757575"));
    }

    @Execution
    public void executar(MongoTemplate mongo) {
        DESPESAS.forEach((nome, aparencia) -> aplicar(mongo, "DESPESA", nome, aparencia));
        RECEITAS.forEach((nome, aparencia) -> aplicar(mongo, "RECEITA", nome, aparencia));
    }

    @RollbackExecution
    public void desfazer(MongoTemplate mongo) {
        mongo.updateMulti(Query.query(Criteria.where("usuarioId").isNull()),
                new Update().unset("icone").unset("cor"), "categorias");
    }

    private static void aplicar(MongoTemplate mongo, String tipo, String nome, Aparencia aparencia) {
        var padrao = Query.query(Criteria.where("usuarioId").isNull().and("tipo").is(tipo).and("nome").is(nome));
        mongo.updateMulti(padrao, new Update().set("icone", aparencia.icone()).set("cor", aparencia.cor()),
                "categorias");
    }
}
