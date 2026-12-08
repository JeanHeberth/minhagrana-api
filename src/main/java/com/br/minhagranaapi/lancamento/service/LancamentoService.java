package com.br.minhagranaapi.lancamento.service;

import com.br.minhagranaapi.categoria.service.CategoriaService;
import com.br.minhagranaapi.conta.service.ContaService;
import com.br.minhagranaapi.lancamento.domain.LancamentoDetalhado;
import com.br.minhagranaapi.lancamento.repository.LancamentoRepository;
import java.time.Clock;
import org.springframework.stereotype.Service;

@Service
public class LancamentoService {

    private final LancamentoRepository lancamentos;
    private final ContaService contas;
    private final CategoriaService categorias;
    private final Clock relogio;

    public LancamentoService(LancamentoRepository lancamentos, ContaService contas, CategoriaService categorias,
            Clock relogio) {
        this.lancamentos = lancamentos;
        this.contas = contas;
        this.categorias = categorias;
        this.relogio = relogio;
    }

    public LancamentoDetalhado criar(String usuarioId, NovoLancamento dados) {
        throw new UnsupportedOperationException("MG-57: a implementar");
    }

    public LancamentoDetalhado pagar(String usuarioId, String id) {
        throw new UnsupportedOperationException("MG-57: a implementar");
    }
}
