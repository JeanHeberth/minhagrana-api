package com.br.minhagranaapi.orcamento.repository;

import static org.springframework.data.mongodb.core.query.Query.query;

import com.br.minhagranaapi.orcamento.domain.Orcamento;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.bson.Document;
import org.bson.types.Decimal128;
import org.bson.types.ObjectId;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Repository;

/** Toda consulta filtra pelo dono (usuarioId), então orçamento de outro usuário nunca é encontrado (RN05). */
@Repository
public class OrcamentoRepository {

    private static final String LANCAMENTOS = "lancamentos";

    private final MongoTemplate mongo;

    public OrcamentoRepository(MongoTemplate mongo) {
        this.mongo = mongo;
    }

    public Orcamento inserir(Orcamento orcamento) {
        return mongo.insert(orcamento);
    }

    public List<Orcamento> inserirTodos(List<Orcamento> orcamentos) {
        return List.copyOf(mongo.insertAll(orcamentos));
    }

    public List<Orcamento> listarDoMes(String usuarioId, String mes) {
        return mongo.find(query(Criteria.where("usuarioId").is(new ObjectId(usuarioId)).and("mes").is(mes)),
                Orcamento.class);
    }

    public Optional<Orcamento> buscar(String usuarioId, String id) {
        return Optional.ofNullable(mongo.findOne(query(daPessoa(usuarioId, id)), Orcamento.class));
    }

    public Optional<Orcamento> buscarDaCategoria(String usuarioId, String categoriaId, String mes) {
        if (!ObjectId.isValid(categoriaId)) {
            return Optional.empty();
        }
        return Optional.ofNullable(mongo.findOne(query(Criteria.where("usuarioId").is(new ObjectId(usuarioId))
                .and("categoriaId").is(new ObjectId(categoriaId)).and("mes").is(mes)), Orcamento.class));
    }

    /** Grava o novo limite e devolve o orçamento atualizado, ou null se ele não for mais do usuário. */
    public Orcamento atualizarLimite(String usuarioId, String id, BigDecimal valorLimite, Instant agora) {
        var mudanca = new Update().set("valorLimite", new Decimal128(valorLimite)).set("atualizadoEm", agora);
        return mongo.findAndModify(query(daPessoa(usuarioId, id)), mudanca,
                FindAndModifyOptions.options().returnNew(true), Orcamento.class);
    }

    public boolean remover(String usuarioId, String id) {
        return mongo.remove(query(daPessoa(usuarioId, id)), Orcamento.class).getDeletedCount() == 1;
    }

    /**
     * Soma das despesas, pagas e pendentes, de cada categoria no mês (RN13). A data é texto AAAA-MM-DD, então o
     * mês inteiro cabe entre AAAA-MM-01 e AAAA-MM-31. A soma roda no MongoDB em Decimal128.
     */
    public Map<String, BigDecimal> gastoPorCategoria(String usuarioId, String mes, Collection<String> categoriaIds) {
        var filtro = Criteria.where("usuarioId").is(new ObjectId(usuarioId))
                .and("tipo").is("DESPESA")
                .and("categoriaId").in(categoriaIds.stream().map(ObjectId::new).toList())
                .and("data").gte(mes + "-01").lte(mes + "-31");
        var agregacao = Aggregation.newAggregation(
                Aggregation.match(filtro),
                contexto -> new Document("$group", new Document("_id", "$categoriaId")
                        .append("gasto", new Document("$sum", "$valor"))));

        var gastos = new HashMap<String, BigDecimal>();
        for (var linha : mongo.aggregate(agregacao, LANCAMENTOS, Document.class)) {
            gastos.put(linha.getObjectId("_id").toHexString(), comoDecimal(linha.get("gasto")));
        }
        return gastos;
    }

    private static BigDecimal comoDecimal(Object valor) {
        return valor instanceof Decimal128 decimal ? decimal.bigDecimalValue() : new BigDecimal(valor.toString());
    }

    private static Criteria daPessoa(String usuarioId, String id) {
        return Criteria.where("_id").is(new ObjectId(id)).and("usuarioId").is(new ObjectId(usuarioId));
    }
}
