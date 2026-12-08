package com.br.minhagranaapi.conta.repository;

import static org.springframework.data.mongodb.core.query.Query.query;

import com.br.minhagranaapi.conta.domain.Conta;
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
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.query.Collation;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Repository;

/** Toda consulta filtra pelo dono (usuarioId), então conta de outro usuário nunca é encontrada (RN05). */
@Repository
public class ContaRepository {

    private static final String LANCAMENTOS = "lancamentos";
    private static final List<String> ENTRADAS = List.of("RECEITA", "TRANSFERENCIA_ENTRADA");
    private static final List<String> TRANSFERENCIAS = List.of("TRANSFERENCIA_SAIDA", "TRANSFERENCIA_ENTRADA");

    private final MongoTemplate mongo;

    public ContaRepository(MongoTemplate mongo) {
        this.mongo = mongo;
    }

    public Conta inserir(Conta conta) {
        return mongo.insert(conta);
    }

    public Optional<Conta> buscar(String usuarioId, String id) {
        return Optional.ofNullable(mongo.findOne(query(daPessoa(usuarioId, id)), Conta.class));
    }

    public List<Conta> listar(String usuarioId, boolean incluirArquivadas) {
        var criterio = Criteria.where("usuarioId").is(new ObjectId(usuarioId));
        if (!incluirArquivadas) {
            criterio.and("arquivada").is(false);
        }
        var consulta = query(criterio).with(Sort.by("nome")).collation(Collation.of("pt").strength(2));
        return mongo.find(consulta, Conta.class);
    }

    /** Grava os campos editáveis e devolve a conta atualizada, ou null se ela não existir mais. */
    public Conta atualizar(Conta conta) {
        var mudanca = new Update().set("nome", conta.getNome()).set("tipo", conta.getTipo().name())
                .set("saldoInicial", new Decimal128(conta.getSaldoInicial()))
                .set("atualizadoEm", conta.getAtualizadoEm());
        if (conta.getCor() == null) {
            mudanca.unset("cor");
        } else {
            mudanca.set("cor", conta.getCor());
        }
        return mongo.findAndModify(query(daPessoa(conta.getUsuarioId(), conta.getId())), mudanca,
                FindAndModifyOptions.options().returnNew(true), Conta.class);
    }

    public boolean alterarArquivada(String usuarioId, String id, boolean arquivada, Instant agora) {
        var mudanca = new Update().set("arquivada", arquivada).set("atualizadoEm", agora);
        return mongo.updateFirst(query(daPessoa(usuarioId, id)), mudanca, Conta.class).getMatchedCount() == 1;
    }

    public boolean possuiLancamentos(String usuarioId, String id) {
        return mongo.exists(query(Criteria.where("usuarioId").is(new ObjectId(usuarioId))
                .and("contaId").is(new ObjectId(id))), LANCAMENTOS);
    }

    public boolean remover(String usuarioId, String id) {
        return mongo.remove(query(daPessoa(usuarioId, id)), Conta.class).getDeletedCount() == 1;
    }

    /**
     * Movimento que entra no saldo (RN04) por conta: receitas e entradas de transferência somam, despesas e
     * saídas subtraem. Lançamento pendente (pago = false) não altera o saldo; transferências sempre contam.
     * A soma roda no MongoDB em Decimal128, sem perda de precisão.
     */
    public Map<String, BigDecimal> movimentoPago(String usuarioId, Collection<String> contaIds) {
        var filtro = Criteria.where("usuarioId").is(new ObjectId(usuarioId))
                .and("contaId").in(contaIds.stream().map(ObjectId::new).toList())
                .orOperator(Criteria.where("pago").is(true), Criteria.where("tipo").in(TRANSFERENCIAS));
        var sinal = new Document("$cond", List.of(new Document("$in", List.of("$tipo", ENTRADAS)),
                "$valor", new Document("$multiply", List.of("$valor", -1))));
        var agregacao = Aggregation.newAggregation(
                Aggregation.match(filtro),
                contexto -> new Document("$group", new Document("_id", "$contaId")
                        .append("movimento", new Document("$sum", sinal))));

        var movimento = new HashMap<String, BigDecimal>();
        for (var linha : mongo.aggregate(agregacao, LANCAMENTOS, Document.class)) {
            movimento.put(linha.getObjectId("_id").toHexString(), comoDecimal(linha.get("movimento")));
        }
        return movimento;
    }

    private static BigDecimal comoDecimal(Object valor) {
        return valor instanceof Decimal128 decimal ? decimal.bigDecimalValue() : new BigDecimal(valor.toString());
    }

    private static Criteria daPessoa(String usuarioId, String id) {
        return Criteria.where("_id").is(new ObjectId(id)).and("usuarioId").is(new ObjectId(usuarioId));
    }
}
