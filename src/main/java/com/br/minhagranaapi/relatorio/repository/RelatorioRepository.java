package com.br.minhagranaapi.relatorio.repository;

import com.br.minhagranaapi.categoria.domain.TipoCategoria;
import com.br.minhagranaapi.relatorio.domain.LinhaCsv;
import com.br.minhagranaapi.relatorio.domain.TotaisDoMes;
import com.br.minhagranaapi.relatorio.domain.TotalPorCategoria;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Repository;

/** Consultas de relatório; toda consulta filtra pelo dono (RN05). */
@Repository
public class RelatorioRepository {

    private final MongoTemplate mongo;

    public RelatorioRepository(MongoTemplate mongo) {
        this.mongo = mongo;
    }

    public List<TotalPorCategoria> totaisPorCategoria(String usuarioId, TipoCategoria tipo, String inicio, String fim) {
        throw new UnsupportedOperationException();
    }

    public Map<String, String> nomesDasCategorias(String usuarioId, Collection<String> ids) {
        throw new UnsupportedOperationException();
    }

    public List<TotaisDoMes> totaisPorMes(String usuarioId, String primeiroMes, String ultimoMes) {
        throw new UnsupportedOperationException();
    }

    public List<LinhaCsv> lancamentosDoPeriodo(String usuarioId, String inicio, String fim) {
        throw new UnsupportedOperationException();
    }
}
