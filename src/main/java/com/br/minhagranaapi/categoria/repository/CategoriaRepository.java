package com.br.minhagranaapi.categoria.repository;

import com.br.minhagranaapi.categoria.domain.Categoria;
import com.br.minhagranaapi.categoria.domain.TipoCategoria;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class CategoriaRepository {

    private final MongoTemplate mongo;

    public CategoriaRepository(MongoTemplate mongo) {
        this.mongo = mongo;
    }

    public List<Categoria> listarVisiveis(String usuarioId, TipoCategoria tipo, boolean apenasAtivas) {
        throw new UnsupportedOperationException();
    }

    public Optional<Categoria> buscarVisivel(String usuarioId, String id) {
        throw new UnsupportedOperationException();
    }

    public boolean nomeDePadrao(TipoCategoria tipo, String nome) {
        throw new UnsupportedOperationException();
    }

    public Categoria inserir(Categoria categoria) {
        throw new UnsupportedOperationException();
    }

    public Categoria atualizar(Categoria categoria) {
        throw new UnsupportedOperationException();
    }

    public boolean alterarAtiva(String usuarioId, String id, boolean ativa, Instant agora) {
        throw new UnsupportedOperationException();
    }

    public boolean possuiLancamentos(String usuarioId, String id) {
        throw new UnsupportedOperationException();
    }

    public boolean remover(String usuarioId, String id) {
        throw new UnsupportedOperationException();
    }
}
