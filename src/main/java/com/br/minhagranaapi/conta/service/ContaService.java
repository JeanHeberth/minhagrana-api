package com.br.minhagranaapi.conta.service;

import com.br.minhagranaapi.conta.domain.Conta;
import com.br.minhagranaapi.conta.domain.ContaComSaldo;
import com.br.minhagranaapi.conta.repository.ContaRepository;
import com.br.minhagranaapi.shared.erro.ConflitoException;
import com.br.minhagranaapi.shared.erro.RecursoNaoEncontradoException;
import com.br.minhagranaapi.shared.erro.RegraDeNegocioException;
import com.br.minhagranaapi.shared.persistencia.TransacoesMongo;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import org.bson.types.ObjectId;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

/**
 * Contas do usuário (HU-08). Toda operação filtra pelo dono, e conta de outro usuário responde 404 (RN05).
 * O saldo atual é o saldo inicial mais o movimento pago da conta (RN04), sempre com duas casas.
 */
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
        var agora = agora();
        var conta = new Conta();
        conta.setUsuarioId(usuarioId);
        aplicar(conta, dados);
        conta.setArquivada(false);
        conta.setCriadoEm(agora);
        conta.setAtualizadoEm(agora);
        try {
            var criada = contas.inserir(conta);
            return new ContaComSaldo(criada, duasCasas(criada.getSaldoInicial()));
        } catch (DuplicateKeyException duplicada) {
            throw nomeRepetido();
        }
    }

    public List<ContaComSaldo> listar(String usuarioId, boolean incluirArquivadas) {
        var lista = contas.listar(usuarioId, incluirArquivadas);
        if (lista.isEmpty()) {
            return List.of();
        }
        var movimento = contas.movimentoPago(usuarioId, lista.stream().map(Conta::getId).toList());
        return lista.stream().map(conta -> comSaldo(conta, movimento)).toList();
    }

    public ContaComSaldo detalhar(String usuarioId, String id) {
        return comSaldo(usuarioId, buscar(usuarioId, id));
    }

    public ContaComSaldo editar(String usuarioId, String id, DadosDaConta dados) {
        var conta = buscar(usuarioId, id);
        aplicar(conta, dados);
        conta.setAtualizadoEm(agora());
        try {
            var editada = contas.atualizar(conta);
            if (editada == null) {
                throw naoEncontrada();
            }
            return comSaldo(usuarioId, editada);
        } catch (DuplicateKeyException duplicada) {
            throw nomeRepetido();
        }
    }

    /** RN06: só exclui conta sem lançamentos; conferência e remoção na mesma transação. */
    public void excluir(String usuarioId, String id) {
        transacoes.executar(() -> {
            buscar(usuarioId, id);
            if (contas.possuiLancamentos(usuarioId, id)) {
                throw new ConflitoException("A conta tem lançamentos e só pode ser arquivada.");
            }
            if (!contas.remover(usuarioId, id)) {
                throw naoEncontrada();
            }
            return null;
        });
    }

    public void arquivar(String usuarioId, String id) {
        alterarArquivada(usuarioId, id, true);
    }

    public void desarquivar(String usuarioId, String id) {
        alterarArquivada(usuarioId, id, false);
    }

    /** Conta do usuário, arquivada ou não; 404 se não existir ou for de outro (RN05). */
    public Conta exigirConta(String usuarioId, String id) {
        throw new UnsupportedOperationException("MG-57: a implementar");
    }

    /** RN07: conta arquivada não recebe lançamentos. Usado pelo módulo de lançamentos. */
    public Conta exigirContaQueAceitaLancamentos(String usuarioId, String id) {
        var conta = buscar(usuarioId, id);
        if (conta.isArquivada()) {
            throw new RegraDeNegocioException("A conta está arquivada e não aceita lançamentos.");
        }
        return conta;
    }

    private void alterarArquivada(String usuarioId, String id, boolean arquivada) {
        if (!ObjectId.isValid(id) || !contas.alterarArquivada(usuarioId, id, arquivada, agora())) {
            throw naoEncontrada();
        }
    }

    private Conta buscar(String usuarioId, String id) {
        if (!ObjectId.isValid(id)) {
            throw naoEncontrada();
        }
        return contas.buscar(usuarioId, id).orElseThrow(ContaService::naoEncontrada);
    }

    private ContaComSaldo comSaldo(String usuarioId, Conta conta) {
        return comSaldo(conta, contas.movimentoPago(usuarioId, List.of(conta.getId())));
    }

    private static ContaComSaldo comSaldo(Conta conta, Map<String, BigDecimal> movimento) {
        var saldo = conta.getSaldoInicial().add(movimento.getOrDefault(conta.getId(), BigDecimal.ZERO));
        return new ContaComSaldo(conta, duasCasas(saldo));
    }

    private static void aplicar(Conta conta, DadosDaConta dados) {
        conta.setNome(dados.nome().strip());
        conta.setTipo(dados.tipo());
        conta.setSaldoInicial(duasCasas(dados.saldoInicial()));
        conta.setCor(dados.cor());
    }

    private static BigDecimal duasCasas(BigDecimal valor) {
        return valor.setScale(2, RoundingMode.HALF_EVEN);
    }

    private Instant agora() {
        return relogio.instant().truncatedTo(ChronoUnit.MILLIS);
    }

    private static RecursoNaoEncontradoException naoEncontrada() {
        return new RecursoNaoEncontradoException("Conta não encontrada.");
    }

    private static ConflitoException nomeRepetido() {
        return new ConflitoException("Já existe uma conta com este nome.");
    }
}
