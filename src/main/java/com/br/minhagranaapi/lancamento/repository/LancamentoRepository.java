package com.br.minhagranaapi.lancamento.repository;

import static org.springframework.data.mongodb.core.query.Query.query;

import com.br.minhagranaapi.lancamento.domain.Lancamento;
import com.br.minhagranaapi.lancamento.domain.Ordenacao;
import com.br.minhagranaapi.lancamento.domain.PeriodoEFiltros;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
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

/** Toda consulta filtra pelo dono (usuarioId), então lançamento de outro usuário nunca é encontrado (RN05). */
@Repository
public class LancamentoRepository {

    private final MongoTemplate mongo;

    public LancamentoRepository(MongoTemplate mongo) {
        this.mongo = mongo;
    }

    public Lancamento inserir(Lancamento lancamento) {
        return mongo.insert(lancamento);
    }

    public List<Lancamento> inserirTodos(List<Lancamento> lancamentos) {
        return List.copyOf(mongo.insertAll(lancamentos));
    }

    public Optional<Lancamento> buscar(String usuarioId, String id) {
        return Optional.ofNullable(mongo.findOne(query(daPessoa(usuarioId, id)), Lancamento.class));
    }

    /** Grava os campos editáveis e devolve o lançamento atualizado, ou null se ele não for mais do usuário. */
    public Lancamento atualizar(Lancamento lancamento) {
        var mudanca = new Update().set("descricao", lancamento.getDescricao())
                .set("valor", new Decimal128(lancamento.getValor())).set("data", lancamento.getData())
                .set("contaId", new ObjectId(lancamento.getContaId()))
                .set("categoriaId", new ObjectId(lancamento.getCategoriaId()))
                .set("pago", lancamento.isPago()).set("observacao", lancamento.getObservacao())
                .set("atualizadoEm", lancamento.getAtualizadoEm());
        return mongo.findAndModify(query(daPessoa(lancamento.getUsuarioId(), lancamento.getId())), mudanca,
                FindAndModifyOptions.options().returnNew(true), Lancamento.class);
    }

    /** Remove os lançamentos do usuário com o mesmo transferenciaId (os dois lados, RN10) e devolve quantos. */
    public long removerPar(String usuarioId, String transferenciaId) {
        return mongo.remove(query(Criteria.where("usuarioId").is(new ObjectId(usuarioId))
                .and("transferenciaId").is(new ObjectId(transferenciaId))), Lancamento.class).getDeletedCount();
    }

    /** Remove as parcelas do grupo com número a partir de {@code aPartirDoNumero} e devolve quantas (MG-73). */
    public long removerParcelas(String usuarioId, String parcelamentoId, int aPartirDoNumero) {
        return mongo.remove(query(Criteria.where("usuarioId").is(new ObjectId(usuarioId))
                .and("parcelamento.grupoId").is(new ObjectId(parcelamentoId))
                .and("parcelamento.numero").gte(aPartirDoNumero)), Lancamento.class).getDeletedCount();
    }

    public boolean remover(String usuarioId, String id) {
        return mongo.remove(query(daPessoa(usuarioId, id)), Lancamento.class).getDeletedCount() == 1;
    }

    /** Marca como pago e, se vier, troca a data. Devolve o lançamento atualizado, ou null se não for do usuário. */
    public Lancamento marcarPago(String usuarioId, String id, String data, Instant agora) {
        var mudanca = new Update().set("pago", true).set("atualizadoEm", agora);
        if (data != null) {
            mudanca.set("data", data);
        }
        return mongo.findAndModify(query(daPessoa(usuarioId, id)), mudanca,
                FindAndModifyOptions.options().returnNew(true), Lancamento.class);
    }

    /** Página do filtro, com desempate por _id para a ordem ser estável entre páginas. */
    public List<Lancamento> listar(String usuarioId, PeriodoEFiltros filtros, Ordenacao ordem, int pagina,
            int tamanho) {
        var direcao = ordem.crescente() ? Sort.Direction.ASC : Sort.Direction.DESC;
        var consulta = query(doFiltro(usuarioId, filtros))
                .with(Sort.by(direcao, ordem.campo()).and(Sort.by(direcao, "_id")))
                .skip((long) pagina * tamanho)
                .limit(tamanho);
        // Só o texto precisa de collation. Nas outras ordenações ela impediria o índice de limitar a data (RNF04).
        if ("descricao".equals(ordem.campo())) {
            consulta.collation(Collation.of("pt").strength(2));
        }
        return mongo.find(consulta, Lancamento.class);
    }

    /** RECEITA e DESPESA do período, por data e id decrescentes, limitadas a {@code limite}. */
    public List<Lancamento> ultimosDoMovimento(String usuarioId, String inicio, String fim, int limite) {
        var filtro = Criteria.where("usuarioId").is(new ObjectId(usuarioId))
                .and("tipo").in("RECEITA", "DESPESA")
                .and("data").gte(inicio).lte(fim);
        return mongo.find(query(filtro).with(Sort.by(Sort.Direction.DESC, "data", "_id")).limit(limite),
                Lancamento.class);
    }

    /** Somas de RECEITA e DESPESA do filtro (pagos e pendentes, salvo filtro de pago), na ordem receitas, despesas. */
    public BigDecimal[] somar(String usuarioId, PeriodoEFiltros filtros) {
        var filtro = new Criteria().andOperator(doFiltro(usuarioId, filtros),
                Criteria.where("tipo").in("RECEITA", "DESPESA"));
        var agregacao = Aggregation.newAggregation(Aggregation.match(filtro),
                contexto -> new Document("$group", new Document("_id", null)
                        .append("receitas", somaDoTipo("RECEITA"))
                        .append("despesas", somaDoTipo("DESPESA"))));
        var resultado = mongo.aggregate(agregacao, "lancamentos", Document.class).getUniqueMappedResult();
        if (resultado == null) {
            return new BigDecimal[] {BigDecimal.ZERO, BigDecimal.ZERO};
        }
        return new BigDecimal[] {decimal(resultado.get("receitas")), decimal(resultado.get("despesas"))};
    }

    private static Document somaDoTipo(String tipo) {
        return new Document("$sum", new Document("$cond",
                List.of(new Document("$eq", List.of("$tipo", tipo)), "$valor", new Decimal128(BigDecimal.ZERO))));
    }

    private static BigDecimal decimal(Object valor) {
        return valor instanceof Decimal128 decimal ? decimal.bigDecimalValue() : new BigDecimal(valor.toString());
    }

    public long contar(String usuarioId, PeriodoEFiltros filtros) {
        return mongo.count(query(doFiltro(usuarioId, filtros)), Lancamento.class);
    }

    public Map<String, String> nomesDasContas(String usuarioId, Collection<String> ids) {
        return nomes("contas", Criteria.where("usuarioId").is(new ObjectId(usuarioId)), ids);
    }

    /** Categorias do usuário ou padrão (usuarioId nulo). */
    public Map<String, String> nomesDasCategorias(String usuarioId, Collection<String> ids) {
        return nomes("categorias", new Criteria().orOperator(Criteria.where("usuarioId").is(new ObjectId(usuarioId)),
                Criteria.where("usuarioId").is(null)), ids);
    }

    private Map<String, String> nomes(String colecao, Criteria dono, Collection<String> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        var consulta = query(new Criteria().andOperator(dono,
                Criteria.where("_id").in(ids.stream().map(ObjectId::new).toList())));
        consulta.fields().include("nome");
        var nomes = new HashMap<String, String>();
        mongo.find(consulta, Document.class, colecao)
                .forEach(documento -> nomes.put(documento.getObjectId("_id").toHexString(), documento.getString("nome")));
        return nomes;
    }

    /** Busca é trecho literal da descrição, sem diferenciar maiúsculas (contrato). */
    private static Criteria doFiltro(String usuarioId, PeriodoEFiltros filtros) {
        var criterio = Criteria.where("usuarioId").is(new ObjectId(usuarioId))
                .and("data").gte(filtros.inicio()).lte(filtros.fim());
        if (filtros.contaId() != null) {
            criterio.and("contaId").is(new ObjectId(filtros.contaId()));
        }
        if (filtros.categoriaId() != null) {
            criterio.and("categoriaId").is(new ObjectId(filtros.categoriaId()));
        }
        if (filtros.tipo() != null) {
            criterio.and("tipo").is(filtros.tipo().name());
        }
        if (filtros.pago() != null) {
            criterio.and("pago").is(filtros.pago());
        }
        if (filtros.busca() != null) {
            criterio.and("descricao").regex(Pattern.quote(filtros.busca()), "i");
        }
        return criterio;
    }

    private static Criteria daPessoa(String usuarioId, String id) {
        return Criteria.where("_id").is(new ObjectId(id)).and("usuarioId").is(new ObjectId(usuarioId));
    }
}
