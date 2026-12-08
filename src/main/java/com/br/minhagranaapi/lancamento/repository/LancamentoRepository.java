package com.br.minhagranaapi.lancamento.repository;

import static org.springframework.data.mongodb.core.query.Query.query;

import com.br.minhagranaapi.lancamento.domain.Lancamento;
import com.br.minhagranaapi.lancamento.domain.Ordenacao;
import com.br.minhagranaapi.lancamento.domain.PeriodoEFiltros;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.bson.types.ObjectId;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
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

    public Optional<Lancamento> buscar(String usuarioId, String id) {
        return Optional.ofNullable(mongo.findOne(query(daPessoa(usuarioId, id)), Lancamento.class));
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

    public List<Lancamento> listar(String usuarioId, PeriodoEFiltros filtros, Ordenacao ordem, int pagina,
            int tamanho) {
        throw new UnsupportedOperationException();
    }

    public long contar(String usuarioId, PeriodoEFiltros filtros) {
        throw new UnsupportedOperationException();
    }

    public Map<String, String> nomesDasContas(String usuarioId, Collection<String> ids) {
        throw new UnsupportedOperationException();
    }

    public Map<String, String> nomesDasCategorias(String usuarioId, Collection<String> ids) {
        throw new UnsupportedOperationException();
    }

    private static Criteria daPessoa(String usuarioId, String id) {
        return Criteria.where("_id").is(new ObjectId(id)).and("usuarioId").is(new ObjectId(usuarioId));
    }
}
