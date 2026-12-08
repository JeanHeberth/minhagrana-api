package com.br.minhagranaapi.conta.repository;

import com.br.minhagranaapi.conta.domain.Conta;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class ContaRepository {

    private final MongoTemplate mongo;

    public ContaRepository(MongoTemplate mongo) {
        this.mongo = mongo;
    }

    public Conta inserir(Conta conta) {
        throw new UnsupportedOperationException();
    }

    public Optional<Conta> buscar(String usuarioId, String id) {
        throw new UnsupportedOperationException();
    }

    public List<Conta> listar(String usuarioId, boolean incluirArquivadas) {
        throw new UnsupportedOperationException();
    }

    public Conta atualizar(Conta conta) {
        throw new UnsupportedOperationException();
    }

    public boolean alterarArquivada(String usuarioId, String id, boolean arquivada, Instant agora) {
        throw new UnsupportedOperationException();
    }

    public boolean possuiLancamentos(String usuarioId, String id) {
        throw new UnsupportedOperationException();
    }

    public boolean remover(String usuarioId, String id) {
        throw new UnsupportedOperationException();
    }

    public Map<String, BigDecimal> movimentoPago(String usuarioId, Collection<String> contaIds) {
        throw new UnsupportedOperationException();
    }
}
