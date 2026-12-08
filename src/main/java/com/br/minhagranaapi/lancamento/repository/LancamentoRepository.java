package com.br.minhagranaapi.lancamento.repository;

import com.br.minhagranaapi.lancamento.domain.Lancamento;
import java.time.Instant;
import java.util.Optional;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class LancamentoRepository {

    private final MongoTemplate mongo;

    public LancamentoRepository(MongoTemplate mongo) {
        this.mongo = mongo;
    }

    public Lancamento inserir(Lancamento lancamento) {
        throw new UnsupportedOperationException();
    }

    public Optional<Lancamento> buscar(String usuarioId, String id) {
        throw new UnsupportedOperationException();
    }

    public Lancamento marcarPago(String usuarioId, String id, String data, Instant agora) {
        throw new UnsupportedOperationException();
    }
}
