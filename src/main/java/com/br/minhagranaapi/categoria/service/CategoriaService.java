package com.br.minhagranaapi.categoria.service;

import com.br.minhagranaapi.categoria.domain.Categoria;
import com.br.minhagranaapi.categoria.domain.TipoCategoria;
import com.br.minhagranaapi.categoria.repository.CategoriaRepository;
import com.br.minhagranaapi.shared.persistencia.TransacoesMongo;
import java.time.Clock;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class CategoriaService {

    private final CategoriaRepository categorias;
    private final TransacoesMongo transacoes;
    private final Clock relogio;

    public CategoriaService(CategoriaRepository categorias, TransacoesMongo transacoes, Clock relogio) {
        this.categorias = categorias;
        this.transacoes = transacoes;
        this.relogio = relogio;
    }

    public List<Categoria> listar(String usuarioId, TipoCategoria tipo, boolean apenasAtivas) {
        throw new UnsupportedOperationException("MG-53: a implementar");
    }

    public Categoria criar(String usuarioId, DadosDaCategoria dados) {
        throw new UnsupportedOperationException("MG-53: a implementar");
    }

    public Categoria exigirPersonalizada(String usuarioId, String id) {
        throw new UnsupportedOperationException("MG-53: a implementar");
    }

    public Categoria editar(String usuarioId, String id, DadosDaCategoria dados) {
        throw new UnsupportedOperationException("MG-53: a implementar");
    }

    public void excluir(String usuarioId, String id) {
        throw new UnsupportedOperationException("MG-53: a implementar");
    }

    public void desativar(String usuarioId, String id) {
        throw new UnsupportedOperationException("MG-53: a implementar");
    }

    public void ativar(String usuarioId, String id) {
        throw new UnsupportedOperationException("MG-53: a implementar");
    }
}
