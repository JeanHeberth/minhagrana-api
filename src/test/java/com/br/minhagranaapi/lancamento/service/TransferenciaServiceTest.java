package com.br.minhagranaapi.lancamento.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.br.minhagranaapi.conta.domain.Conta;
import com.br.minhagranaapi.conta.service.ContaService;
import com.br.minhagranaapi.lancamento.domain.Lancamento;
import com.br.minhagranaapi.lancamento.domain.TipoLancamento;
import com.br.minhagranaapi.lancamento.repository.LancamentoRepository;
import com.br.minhagranaapi.shared.erro.RecursoNaoEncontradoException;
import com.br.minhagranaapi.shared.erro.RegraDeNegocioException;
import com.br.minhagranaapi.shared.persistencia.TransacoesMongo;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

/** Regras da HU-13 (MG-69): RN07, RN10, decisões D1 a D6. */
class TransferenciaServiceTest {

    private static final Instant AGORA = Instant.parse("2026-12-09T18:00:00.123456Z");
    private static final String USUARIO = "665f1c2a9b1e8a3d4c5b6a01";
    private static final String NUBANK = "665f1c2a9b1e8a3d4c5b6a10";
    private static final String INTER = "665f1c2a9b1e8a3d4c5b6a11";

    private final LancamentoRepository repositorio = mock(LancamentoRepository.class);
    private final ContaService contas = mock(ContaService.class);
    private final TransacoesMongo transacoes = mock(TransacoesMongo.class);
    private final TransferenciaService servico = new TransferenciaService(repositorio, contas, transacoes,
            Clock.fixed(AGORA, ZoneOffset.UTC));
    private final ArrayList<Lancamento> gravados = new ArrayList<>();

    @SuppressWarnings("unchecked")
    private void cenario(boolean origemArquivada, boolean destinoArquivada) {
        when(contas.exigirConta(USUARIO, NUBANK)).thenReturn(conta(NUBANK, "Nubank", origemArquivada));
        when(contas.exigirConta(USUARIO, INTER)).thenReturn(conta(INTER, "Inter", destinoArquivada));
        doAnswer(chamada -> ((Supplier<Object>) chamada.getArgument(0)).get()).when(transacoes).executar(any());
        when(repositorio.inserir(any(Lancamento.class))).thenAnswer(chamada -> {
            Lancamento novo = chamada.getArgument(0);
            novo.setId("665f1c2a9b1e8a3d4c5b6a7" + gravados.size());
            gravados.add(novo);
            return novo;
        });
    }

    private static Conta conta(String id, String nome, boolean arquivada) {
        var conta = new Conta();
        conta.setId(id);
        conta.setNome(nome);
        conta.setArquivada(arquivada);
        return conta;
    }

    private static NovaTransferencia dados(String origem, String destino, String descricao) {
        return new NovaTransferencia(origem, destino, new BigDecimal("500.5"), LocalDate.of(2027, 1, 8), descricao);
    }

    @Test
    void criaOsDoisLadosLigadosPorTransferenciaIdNumaTransacao() {
        cenario(false, false);

        var criada = servico.criar(USUARIO, dados(NUBANK, INTER, "  Reserva  "));

        assertThat(gravados).hasSize(2);
        var saida = gravados.get(0);
        var entrada = gravados.get(1);
        assertThat(saida.getTipo()).isEqualTo(TipoLancamento.TRANSFERENCIA_SAIDA);
        assertThat(saida.getContaId()).isEqualTo(NUBANK);
        assertThat(entrada.getTipo()).isEqualTo(TipoLancamento.TRANSFERENCIA_ENTRADA);
        assertThat(entrada.getContaId()).isEqualTo(INTER);
        assertThat(saida.getTransferenciaId()).isNotNull().isEqualTo(entrada.getTransferenciaId())
                .isEqualTo(criada.id());
        for (var lado : gravados) {
            assertThat(lado.getUsuarioId()).isEqualTo(USUARIO);
            assertThat(lado.getCategoriaId()).isNull();
            assertThat(lado.getObservacao()).isNull();
            assertThat(lado.isPago()).isTrue();
            assertThat(lado.getDescricao()).isEqualTo("Reserva");
            assertThat(lado.getValor()).isEqualByComparingTo("500.50").hasScaleOf(2);
            assertThat(lado.getData()).isEqualTo("2027-01-08");
            assertThat(lado.getCriadoEm()).isEqualTo(Instant.parse("2026-12-09T18:00:00.123Z"));
        }
        assertThat(criada.saida().lancamento()).isSameAs(saida);
        assertThat(criada.entrada().conta().nome()).isEqualTo("Inter");
        verify(transacoes).executar(any());
    }

    @Test
    void descricaoAusenteVaziaOuEmBrancoViraTransferencia() {
        for (var descricao : new String[] {null, "", "   "}) {
            gravados.clear();
            cenario(false, false);

            servico.criar(USUARIO, dados(NUBANK, INTER, descricao));

            assertThat(gravados).extracting(Lancamento::getDescricao).containsOnly("Transferência");
        }
    }

    @Test
    void mesmaContaResponde422SemGravar() {
        cenario(false, false);

        assertThatThrownBy(() -> servico.criar(USUARIO, dados(NUBANK, NUBANK, null)))
                .isInstanceOf(RegraDeNegocioException.class);
        verify(repositorio, never()).inserir(any());
    }

    @Test
    void mesmaContaArquivadaResponde422PelaMesmaConta() {
        cenario(true, true);

        assertThatThrownBy(() -> servico.criar(USUARIO, dados(NUBANK, NUBANK, null)))
                .isInstanceOf(RegraDeNegocioException.class).hasMessageContaining("diferentes");
    }

    @Test
    void contaArquivadaComoOrigemOuDestinoResponde422() {
        for (var arquivadas : new boolean[][] {{true, false}, {false, true}}) {
            cenario(arquivadas[0], arquivadas[1]);

            assertThatThrownBy(() -> servico.criar(USUARIO, dados(NUBANK, INTER, null)))
                    .isInstanceOf(RegraDeNegocioException.class).hasMessageContaining("arquivada");
        }
        verify(repositorio, never()).inserir(any());
    }

    @Test
    void contaDeOutroUsuarioResponde404AntesDaRegraDeNegocio() {
        cenario(true, false);
        when(contas.exigirConta(USUARIO, INTER)).thenThrow(new RecursoNaoEncontradoException("Conta não encontrada."));

        assertThatThrownBy(() -> servico.criar(USUARIO, dados(NUBANK, INTER, null)))
                .isInstanceOf(RecursoNaoEncontradoException.class);
        verify(repositorio, never()).inserir(any());
    }

    @Test
    void excluirRemoveOParNumaTransacao() {
        cenario(false, false);
        when(repositorio.removerPar(USUARIO, INTER)).thenReturn(2L);

        servico.excluir(USUARIO, INTER);

        verify(repositorio).removerPar(USUARIO, INTER);
    }

    @Test
    void excluirIdInexistenteOuInvalidoResponde404() {
        cenario(false, false);
        when(repositorio.removerPar(USUARIO, INTER)).thenReturn(0L);

        assertThatThrownBy(() -> servico.excluir(USUARIO, INTER)).isInstanceOf(RecursoNaoEncontradoException.class);
        assertThatThrownBy(() -> servico.excluir(USUARIO, "xyz")).isInstanceOf(RecursoNaoEncontradoException.class);
        verify(repositorio, never()).removerPar(USUARIO, "xyz");
    }
}
