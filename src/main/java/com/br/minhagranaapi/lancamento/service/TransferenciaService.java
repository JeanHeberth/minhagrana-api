package com.br.minhagranaapi.lancamento.service;

import com.br.minhagranaapi.conta.domain.Conta;
import com.br.minhagranaapi.conta.service.ContaService;
import com.br.minhagranaapi.lancamento.domain.Lancamento;
import com.br.minhagranaapi.lancamento.domain.LancamentoDetalhado;
import com.br.minhagranaapi.lancamento.domain.Referencia;
import com.br.minhagranaapi.lancamento.domain.TipoLancamento;
import com.br.minhagranaapi.lancamento.repository.LancamentoRepository;
import com.br.minhagranaapi.shared.erro.RecursoNaoEncontradoException;
import com.br.minhagranaapi.shared.erro.RegraDeNegocioException;
import com.br.minhagranaapi.shared.persistencia.TransacoesMongo;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import org.bson.types.ObjectId;
import org.springframework.stereotype.Service;

/**
 * Transferência entre contas do mesmo usuário (HU-13, RN10): dois lançamentos ligados por transferenciaId, gravados
 * numa transação, sempre pagos e sem categoria. Propriedade das contas antes das regras (RNF02); mesma conta antes de
 * conta arquivada (decisão D5 do MG-69). O saldo vem da agregação das contas (RN04).
 */
@Service
public class TransferenciaService {

    private static final String DESCRICAO_PADRAO = "Transferência";

    private final LancamentoRepository lancamentos;
    private final ContaService contas;
    private final TransacoesMongo transacoes;
    private final Clock relogio;

    public TransferenciaService(LancamentoRepository lancamentos, ContaService contas, TransacoesMongo transacoes,
            Clock relogio) {
        this.lancamentos = lancamentos;
        this.contas = contas;
        this.transacoes = transacoes;
        this.relogio = relogio;
    }

    public TransferenciaCriada criar(String usuarioId, NovaTransferencia dados) {
        var origem = contas.exigirConta(usuarioId, dados.contaOrigemId());
        var destino = contas.exigirConta(usuarioId, dados.contaDestinoId());
        if (origem.getId().equals(destino.getId())) {
            throw new RegraDeNegocioException("A origem e o destino da transferência devem ser contas diferentes.");
        }
        if (origem.isArquivada() || destino.isArquivada()) {
            throw new RegraDeNegocioException("A conta está arquivada e não aceita transferências.");
        }
        var id = new ObjectId().toHexString();
        return transacoes.executar(() -> new TransferenciaCriada(id,
                gravar(usuarioId, id, TipoLancamento.TRANSFERENCIA_SAIDA, origem, dados),
                gravar(usuarioId, id, TipoLancamento.TRANSFERENCIA_ENTRADA, destino, dados)));
    }

    /** Exclui os dois lados; id inexistente, de lançamento comum ou de outro usuário responde 404 (RN05). */
    public void excluir(String usuarioId, String id) {
        var removidos = ObjectId.isValid(id)
                ? transacoes.executar(() -> lancamentos.removerPar(usuarioId, id)) : 0L;
        if (removidos == 0) {
            throw new RecursoNaoEncontradoException("Transferência não encontrada.");
        }
    }

    private LancamentoDetalhado gravar(String usuarioId, String id, TipoLancamento tipo, Conta conta,
            NovaTransferencia dados) {
        var agora = relogio.instant().truncatedTo(ChronoUnit.MILLIS);
        var lado = new Lancamento();
        lado.setUsuarioId(usuarioId);
        lado.setContaId(conta.getId());
        lado.setTransferenciaId(id);
        lado.setTipo(tipo);
        lado.setDescricao(descricao(dados.descricao()));
        lado.setValor(dados.valor().setScale(2, RoundingMode.HALF_EVEN));
        lado.setData(dados.data().toString());
        lado.setPago(true);
        lado.setCriadoEm(agora);
        lado.setAtualizadoEm(agora);
        return new LancamentoDetalhado(lancamentos.inserir(lado), new Referencia(conta.getId(), conta.getNome()), null);
    }

    private static String descricao(String informada) {
        var limpa = informada == null ? "" : informada.strip();
        return limpa.isEmpty() ? DESCRICAO_PADRAO : limpa;
    }
}
