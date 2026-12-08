package com.br.minhagranaapi.conta.service;

import com.br.minhagranaapi.conta.domain.Conta;
import com.br.minhagranaapi.conta.domain.ContaComSaldo;
import com.br.minhagranaapi.conta.repository.ContaRepository;
import com.br.minhagranaapi.shared.persistencia.TransacoesMongo;
import java.time.Clock;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class ContaService {

    private final ContaRepository contas;
    private final TransacoesMongo transacoes;
    private final Clock relogio;

    public ContaService(ContaRepository contas, TransacoesMongo transacoes, Clock relogio) {
        this.contas = contas;
        this.transacoes = transacoes;
        this.relogio = relogio;
    }

    public ContaComSaldo criar(String usuarioId, DadosDaConta dados) {
        throw new UnsupportedOperationException("MG-49: a implementar");
    }

    public List<ContaComSaldo> listar(String usuarioId, boolean incluirArquivadas) {
        throw new UnsupportedOperationException("MG-49: a implementar");
    }

    public ContaComSaldo detalhar(String usuarioId, String id) {
        throw new UnsupportedOperationException("MG-49: a implementar");
    }

    public ContaComSaldo editar(String usuarioId, String id, DadosDaConta dados) {
        throw new UnsupportedOperationException("MG-49: a implementar");
    }

    public void excluir(String usuarioId, String id) {
        throw new UnsupportedOperationException("MG-49: a implementar");
    }

    public void arquivar(String usuarioId, String id) {
        throw new UnsupportedOperationException("MG-49: a implementar");
    }

    public void desarquivar(String usuarioId, String id) {
        throw new UnsupportedOperationException("MG-49: a implementar");
    }

    public Conta exigirContaQueAceitaLancamentos(String usuarioId, String id) {
        throw new UnsupportedOperationException("MG-49: a implementar");
    }
}
