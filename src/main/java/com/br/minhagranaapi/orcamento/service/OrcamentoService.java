package com.br.minhagranaapi.orcamento.service;

import com.br.minhagranaapi.categoria.service.CategoriaService;
import com.br.minhagranaapi.orcamento.domain.Orcamento;
import com.br.minhagranaapi.orcamento.domain.OrcamentoComGasto;
import com.br.minhagranaapi.orcamento.repository.OrcamentoRepository;
import com.br.minhagranaapi.shared.persistencia.TransacoesMongo;
import java.math.BigDecimal;
import java.time.Clock;
import java.util.List;
import org.springframework.stereotype.Service;

/** Orçamentos mensais por categoria de despesa (HU-15, HU-16). */
@Service
public class OrcamentoService {

    public OrcamentoService(OrcamentoRepository orcamentos, CategoriaService categorias, TransacoesMongo transacoes,
            Clock relogio) {
    }

    public List<OrcamentoComGasto> listar(String usuarioId, String mes) {
        throw new UnsupportedOperationException();
    }

    public OrcamentoComGasto criar(String usuarioId, String categoriaId, String mes, BigDecimal valorLimite) {
        throw new UnsupportedOperationException();
    }

    public List<OrcamentoComGasto> copiar(String usuarioId, String de, String para) {
        throw new UnsupportedOperationException();
    }

    public Orcamento exigir(String usuarioId, String id) {
        throw new UnsupportedOperationException();
    }

    public OrcamentoComGasto editar(String usuarioId, String id, BigDecimal valorLimite) {
        throw new UnsupportedOperationException();
    }

    public void excluir(String usuarioId, String id) {
        throw new UnsupportedOperationException();
    }
}
