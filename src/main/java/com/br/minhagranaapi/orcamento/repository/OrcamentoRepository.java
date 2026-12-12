package com.br.minhagranaapi.orcamento.repository;

import com.br.minhagranaapi.orcamento.domain.Orcamento;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Repository;

/** Toda consulta filtra pelo dono (usuarioId), então orçamento de outro usuário nunca é encontrado (RN05). */
@Repository
public class OrcamentoRepository {

    public Orcamento inserir(Orcamento orcamento) {
        throw new UnsupportedOperationException();
    }

    public List<Orcamento> inserirTodos(List<Orcamento> orcamentos) {
        throw new UnsupportedOperationException();
    }

    public List<Orcamento> listarDoMes(String usuarioId, String mes) {
        throw new UnsupportedOperationException();
    }

    public Optional<Orcamento> buscar(String usuarioId, String id) {
        throw new UnsupportedOperationException();
    }

    public Orcamento atualizarLimite(String usuarioId, String id, BigDecimal valorLimite, Instant agora) {
        throw new UnsupportedOperationException();
    }

    public boolean remover(String usuarioId, String id) {
        throw new UnsupportedOperationException();
    }

    public Map<String, BigDecimal> gastoPorCategoria(String usuarioId, String mes, Collection<String> categoriaIds) {
        throw new UnsupportedOperationException();
    }
}
