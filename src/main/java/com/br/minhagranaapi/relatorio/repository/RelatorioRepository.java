package com.br.minhagranaapi.relatorio.repository;

import static org.springframework.data.mongodb.core.query.Query.query;

import com.br.minhagranaapi.categoria.domain.TipoCategoria;
import com.br.minhagranaapi.lancamento.domain.Lancamento;
import com.br.minhagranaapi.relatorio.domain.LinhaCsv;
import com.br.minhagranaapi.relatorio.domain.TotaisDoMes;
import com.br.minhagranaapi.relatorio.domain.TotalPorCategoria;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.bson.Document;
import org.bson.types.Decimal128;
import org.bson.types.ObjectId;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.stereotype.Repository;

/**
 * Consultas de relatório (HU-18). Toda consulta filtra pelo dono (RN05) e só considera RECEITA e DESPESA, então
 * transferências ficam de fora. A data é texto AAAA-MM-DD; os meses cabem entre AAAA-MM-01 e AAAA-MM-31.
 */
@Repository
public class RelatorioRepository {

    private static final String LANCAMENTOS = "lancamentos";
    private static final List<String> TIPOS_DE_MOVIMENTO = List.of("RECEITA", "DESPESA");

    private final MongoTemplate mongo;

    public RelatorioRepository(MongoTemplate mongo) {
        this.mongo = mongo;
    }

    /** Soma dos lançamentos pagos do tipo, agrupados por categoria. */
    public List<TotalPorCategoria> totaisPorCategoria(String usuarioId, TipoCategoria tipo, String inicio, String fim) {
        var filtro = Criteria.where("usuarioId").is(new ObjectId(usuarioId))
                .and("tipo").is(tipo.name())
                .and("pago").is(true)
                .and("categoriaId").ne(null)
                .and("data").gte(inicio).lte(fim);
        var agregacao = Aggregation.newAggregation(Aggregation.match(filtro),
                contexto -> new Document("$group", new Document("_id", "$categoriaId")
                        .append("valor", new Document("$sum", "$valor"))));
        var totais = new ArrayList<TotalPorCategoria>();
        for (var linha : mongo.aggregate(agregacao, LANCAMENTOS, Document.class)) {
            totais.add(new TotalPorCategoria(linha.getObjectId("_id").toHexString(), decimal(linha.get("valor"))));
        }
        return totais;
    }

    /** Categorias do usuário ou padrão (usuarioId nulo). */
    public Map<String, String> nomesDasCategorias(String usuarioId, Collection<String> ids) {
        return nomes("categorias", new Criteria().orOperator(Criteria.where("usuarioId").is(new ObjectId(usuarioId)),
                Criteria.where("usuarioId").is(null)), ids);
    }

    /** Receitas e despesas pagas por mês, de {@code primeiroMes} a {@code ultimoMes} (AAAA-MM), sem os meses vazios. */
    public List<TotaisDoMes> totaisPorMes(String usuarioId, String primeiroMes, String ultimoMes) {
        var filtro = Criteria.where("usuarioId").is(new ObjectId(usuarioId))
                .and("tipo").in(TIPOS_DE_MOVIMENTO)
                .and("pago").is(true)
                .and("data").gte(primeiroMes + "-01").lte(ultimoMes + "-31");
        var agregacao = Aggregation.newAggregation(Aggregation.match(filtro),
                contexto -> new Document("$group", new Document("_id",
                        new Document("mes", new Document("$substrBytes", List.of("$data", 0, 7)))
                                .append("tipo", "$tipo"))
                        .append("valor", new Document("$sum", "$valor"))));
        var porMes = new TreeMap<String, BigDecimal[]>();
        for (var linha : mongo.aggregate(agregacao, LANCAMENTOS, Document.class)) {
            var chave = linha.get("_id", Document.class);
            var somas = porMes.computeIfAbsent(chave.getString("mes"),
                    mes -> new BigDecimal[] {BigDecimal.ZERO, BigDecimal.ZERO});
            somas["RECEITA".equals(chave.getString("tipo")) ? 0 : 1] = decimal(linha.get("valor"));
        }
        return porMes.entrySet().stream()
                .map(entrada -> new TotaisDoMes(entrada.getKey(), entrada.getValue()[0], entrada.getValue()[1]))
                .toList();
    }

    /** Pagos e pendentes do período, por data crescente e desempate pelo id. */
    public List<LinhaCsv> lancamentosDoPeriodo(String usuarioId, String inicio, String fim) {
        var filtro = Criteria.where("usuarioId").is(new ObjectId(usuarioId))
                .and("tipo").in(TIPOS_DE_MOVIMENTO)
                .and("data").gte(inicio).lte(fim);
        var lancamentos = mongo.find(query(filtro).with(Sort.by(Sort.Direction.ASC, "data", "_id")),
                Lancamento.class);
        var contas = nomes("contas", Criteria.where("usuarioId").is(new ObjectId(usuarioId)),
                lancamentos.stream().map(Lancamento::getContaId).distinct().toList());
        var categorias = nomesDasCategorias(usuarioId, lancamentos.stream().map(Lancamento::getCategoriaId)
                .filter(java.util.Objects::nonNull).distinct().toList());
        return lancamentos.stream()
                .map(l -> new LinhaCsv(l.getData(), l.getDescricao(), contas.get(l.getContaId()),
                        l.getCategoriaId() == null ? null : categorias.get(l.getCategoriaId()), l.getTipo(),
                        l.getValor(), l.isPago()))
                .toList();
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

    private static BigDecimal decimal(Object valor) {
        return valor instanceof Decimal128 decimal ? decimal.bigDecimalValue() : new BigDecimal(valor.toString());
    }
}
