package com.br.minhagranaapi.conta.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.br.minhagranaapi.conta.domain.Conta;
import com.br.minhagranaapi.conta.domain.TipoConta;
import com.br.minhagranaapi.conta.repository.ContaRepository;
import com.br.minhagranaapi.shared.erro.ConflitoException;
import com.br.minhagranaapi.shared.erro.RecursoNaoEncontradoException;
import com.br.minhagranaapi.shared.erro.RegraDeNegocioException;
import com.br.minhagranaapi.shared.persistencia.TransacoesMongo;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;

/** Regras da HU-08 (MG-49): RN04 saldo, RN05 isolamento, RN06 exclusão, RN07 arquivada e nome único. */
class ContaServiceTest {

    private static final Instant AGORA = Instant.parse("2026-12-08T15:00:00.123456Z");
    private static final Instant AGORA_MS = Instant.parse("2026-12-08T15:00:00.123Z");
    private static final String USUARIO = "665f1c2a9b1e8a3d4c5b6a01";
    private static final String CONTA = "665f1c2a9b1e8a3d4c5b6a10";

    private final ContaRepository repositorio = mock(ContaRepository.class);
    private final TransacoesMongo transacoes = mock(TransacoesMongo.class);
    private final ContaService servico = new ContaService(repositorio, transacoes, Clock.fixed(AGORA, ZoneOffset.UTC));

    @BeforeEach
    @SuppressWarnings("unchecked")
    void transacaoExecutaAOperacao() {
        when(transacoes.executar(any())).thenAnswer(chamada -> ((Supplier<Object>) chamada.getArgument(0)).get());
    }

    private static DadosDaConta dados(String nome, String saldoInicial) {
        return new DadosDaConta(nome, TipoConta.CORRENTE, new BigDecimal(saldoInicial), "#12805C");
    }

    private static Conta conta(String id, String saldoInicial, boolean arquivada) {
        var conta = new Conta();
        conta.setId(id);
        conta.setUsuarioId(USUARIO);
        conta.setNome("Nubank");
        conta.setTipo(TipoConta.CORRENTE);
        conta.setSaldoInicial(new BigDecimal(saldoInicial));
        conta.setArquivada(arquivada);
        return conta;
    }

    private void contaExiste(Conta conta) {
        when(repositorio.buscar(USUARIO, conta.getId())).thenReturn(Optional.of(conta));
    }

    @Test
    void criaContaComNomeSemEspacosDonoDatasESaldoAtualIgualAoInicial() {
        when(repositorio.inserir(any(Conta.class))).thenAnswer(chamada -> {
            Conta nova = chamada.getArgument(0);
            nova.setId(CONTA);
            return nova;
        });

        var criada = servico.criar(USUARIO, dados("  Nubank  ", "1500.5"));

        var conta = criada.conta();
        assertThat(conta.getId()).isEqualTo(CONTA);
        assertThat(conta.getUsuarioId()).isEqualTo(USUARIO);
        assertThat(conta.getNome()).isEqualTo("Nubank");
        assertThat(conta.getTipo()).isEqualTo(TipoConta.CORRENTE);
        assertThat(conta.getCor()).isEqualTo("#12805C");
        assertThat(conta.isArquivada()).isFalse();
        assertThat(conta.getSaldoInicial()).isEqualByComparingTo("1500.50");
        assertThat(conta.getCriadoEm()).isEqualTo(AGORA_MS);
        assertThat(conta.getAtualizadoEm()).isEqualTo(AGORA_MS);
        assertThat(criada.saldoAtual()).isEqualTo(new BigDecimal("1500.50"));
    }

    @Test
    void nomeRepetidoDoMesmoUsuarioDa409() {
        when(repositorio.inserir(any(Conta.class))).thenThrow(new DuplicateKeyException("E11000"));

        assertThatThrownBy(() -> servico.criar(USUARIO, dados("Nubank", "0")))
                .isInstanceOf(ConflitoException.class)
                .hasMessage("Já existe uma conta com este nome.");
    }

    @Test
    void saldoAtualSegueRn04SomandoOMovimentoPagoAoSaldoInicial() {
        contaExiste(conta(CONTA, "1500.00", false));
        when(repositorio.movimentoPago(USUARIO, List.of(CONTA))).thenReturn(Map.of(CONTA, new BigDecimal("2715.8")));

        var detalhe = servico.detalhar(USUARIO, CONTA);

        assertThat(detalhe.saldoAtual()).isEqualTo(new BigDecimal("4215.80"));
    }

    @Test
    void listaCadaContaComOSeuSaldoEContaSemMovimentoFicaComOSaldoInicial() {
        var outra = "665f1c2a9b1e8a3d4c5b6a11";
        when(repositorio.listar(USUARIO, false)).thenReturn(List.of(conta(CONTA, "100", false), conta(outra, "-50.5", false)));
        when(repositorio.movimentoPago(USUARIO, List.of(CONTA, outra))).thenReturn(Map.of(CONTA, new BigDecimal("-30.25")));

        var lista = servico.listar(USUARIO, false);

        assertThat(lista).extracting(item -> item.conta().getId()).containsExactly(CONTA, outra);
        assertThat(lista).extracting(item -> item.saldoAtual())
                .containsExactly(new BigDecimal("69.75"), new BigDecimal("-50.50"));
    }

    @Test
    void contaInexistenteDeOutroUsuarioOuComIdInvalidoDa404() {
        when(repositorio.buscar(anyString(), anyString())).thenReturn(Optional.empty());

        for (var id : List.of(CONTA, "nao-e-objectid", "665F1C2A9B1E8A3D4C5B6A10")) {
            assertThatThrownBy(() -> servico.detalhar(USUARIO, id))
                    .isInstanceOf(RecursoNaoEncontradoException.class)
                    .hasMessage("Conta não encontrada.");
        }
        verify(repositorio, never()).buscar(USUARIO, "nao-e-objectid");
    }

    @Test
    void editaNomeTipoSaldoInicialECorMantendoDonoECriacao() {
        var existente = conta(CONTA, "10", true);
        existente.setCriadoEm(Instant.parse("2026-01-01T00:00:00Z"));
        contaExiste(existente);
        when(repositorio.atualizar(any(Conta.class))).thenAnswer(chamada -> chamada.getArgument(0));
        when(repositorio.movimentoPago(USUARIO, List.of(CONTA))).thenReturn(Map.of());

        var editada = servico.editar(USUARIO, CONTA,
                new DadosDaConta(" Inter ", TipoConta.CARTAO_CREDITO, new BigDecimal("-200"), null));

        var conta = editada.conta();
        assertThat(conta.getNome()).isEqualTo("Inter");
        assertThat(conta.getTipo()).isEqualTo(TipoConta.CARTAO_CREDITO);
        assertThat(conta.getCor()).isNull();
        assertThat(conta.isArquivada()).isTrue();
        assertThat(conta.getUsuarioId()).isEqualTo(USUARIO);
        assertThat(conta.getCriadoEm()).isEqualTo(Instant.parse("2026-01-01T00:00:00Z"));
        assertThat(conta.getAtualizadoEm()).isEqualTo(AGORA_MS);
        assertThat(editada.saldoAtual()).isEqualTo(new BigDecimal("-200.00"));
    }

    @Test
    void editarDeOutroUsuarioDa404EComNomeRepetidoDa409() {
        when(repositorio.buscar(anyString(), anyString())).thenReturn(Optional.empty());
        assertThatThrownBy(() -> servico.editar(USUARIO, CONTA, dados("Inter", "0")))
                .isInstanceOf(RecursoNaoEncontradoException.class);
        verify(repositorio, never()).atualizar(any());

        contaExiste(conta(CONTA, "0", false));
        when(repositorio.atualizar(any(Conta.class))).thenThrow(new DuplicateKeyException("E11000"));
        assertThatThrownBy(() -> servico.editar(USUARIO, CONTA, dados("Inter", "0")))
                .isInstanceOf(ConflitoException.class)
                .hasMessage("Já existe uma conta com este nome.");
    }

    @Test
    void edicaoQueNaoEncontraMaisAContaDa404() {
        contaExiste(conta(CONTA, "0", false));
        when(repositorio.atualizar(any(Conta.class))).thenReturn(null);

        assertThatThrownBy(() -> servico.editar(USUARIO, CONTA, dados("Inter", "0")))
                .isInstanceOf(RecursoNaoEncontradoException.class);
    }

    @Test
    void excluiContaSemLancamentosDentroDeUmaTransacao() {
        contaExiste(conta(CONTA, "0", false));
        when(repositorio.possuiLancamentos(USUARIO, CONTA)).thenReturn(false);
        when(repositorio.remover(USUARIO, CONTA)).thenReturn(true);

        servico.excluir(USUARIO, CONTA);

        verify(transacoes).executar(any());
        verify(repositorio).remover(USUARIO, CONTA);
    }

    @Test
    void contaComLancamentosNaoPodeSerExcluidaRn06() {
        contaExiste(conta(CONTA, "0", false));
        when(repositorio.possuiLancamentos(USUARIO, CONTA)).thenReturn(true);

        assertThatThrownBy(() -> servico.excluir(USUARIO, CONTA))
                .isInstanceOf(ConflitoException.class)
                .hasMessage("A conta tem lançamentos e só pode ser arquivada.");
        verify(repositorio, never()).remover(anyString(), anyString());
    }

    @Test
    void excluirContaDeOutroUsuarioDa404() {
        when(repositorio.possuiLancamentos(anyString(), anyString())).thenReturn(false);
        when(repositorio.remover(anyString(), anyString())).thenReturn(false);

        assertThatThrownBy(() -> servico.excluir(USUARIO, CONTA)).isInstanceOf(RecursoNaoEncontradoException.class);
        assertThatThrownBy(() -> servico.excluir(USUARIO, "x")).isInstanceOf(RecursoNaoEncontradoException.class);
    }

    @Test
    void arquivaEDesarquivaSomenteContaDoUsuario() {
        when(repositorio.alterarArquivada(USUARIO, CONTA, true, AGORA_MS)).thenReturn(true);
        when(repositorio.alterarArquivada(USUARIO, CONTA, false, AGORA_MS)).thenReturn(true);

        servico.arquivar(USUARIO, CONTA);
        servico.desarquivar(USUARIO, CONTA);

        verify(repositorio).alterarArquivada(USUARIO, CONTA, true, AGORA_MS);
        verify(repositorio).alterarArquivada(USUARIO, CONTA, false, AGORA_MS);
    }

    @Test
    void arquivarOuDesarquivarContaDeOutroUsuarioDa404() {
        when(repositorio.alterarArquivada(anyString(), anyString(), anyBoolean(), any())).thenReturn(false);

        assertThatThrownBy(() -> servico.arquivar(USUARIO, CONTA)).isInstanceOf(RecursoNaoEncontradoException.class);
        assertThatThrownBy(() -> servico.desarquivar(USUARIO, CONTA)).isInstanceOf(RecursoNaoEncontradoException.class);
        assertThatThrownBy(() -> servico.arquivar(USUARIO, "x")).isInstanceOf(RecursoNaoEncontradoException.class);
        verify(repositorio, never()).alterarArquivada(eq(USUARIO), eq("x"), anyBoolean(), any());
    }

    @Test
    void contaArquivadaNaoAceitaLancamentosRn07() {
        contaExiste(conta(CONTA, "0", true));

        assertThatThrownBy(() -> servico.exigirContaQueAceitaLancamentos(USUARIO, CONTA))
                .isInstanceOf(RegraDeNegocioException.class)
                .hasMessage("A conta está arquivada e não aceita lançamentos.");
    }

    @Test
    void contaAtivaDoUsuarioAceitaLancamentosEDeOutroUsuarioDa404() {
        var ativa = conta(CONTA, "0", false);
        contaExiste(ativa);
        assertThat(servico.exigirContaQueAceitaLancamentos(USUARIO, CONTA)).isSameAs(ativa);

        when(repositorio.buscar(USUARIO, "665f1c2a9b1e8a3d4c5b6a99")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> servico.exigirContaQueAceitaLancamentos(USUARIO, "665f1c2a9b1e8a3d4c5b6a99"))
                .isInstanceOf(RecursoNaoEncontradoException.class);
    }

    @Test
    void listaVaziaNaoConsultaMovimento() {
        when(repositorio.listar(USUARIO, true)).thenReturn(List.of());

        assertThat(servico.listar(USUARIO, true)).isEmpty();
        verify(repositorio, never()).movimentoPago(anyString(), anyCollection());
    }

    @Test
    void exigirContaDevolveAContaDoUsuarioMesmoArquivadaE404ParaOutroUsuarioOuIdInvalido() {
        var arquivada = conta(CONTA, "0", true);
        contaExiste(arquivada);
        assertThat(servico.exigirConta(USUARIO, CONTA)).isSameAs(arquivada);

        when(repositorio.buscar(USUARIO, "665f1c2a9b1e8a3d4c5b6a99")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> servico.exigirConta(USUARIO, "665f1c2a9b1e8a3d4c5b6a99"))
                .isInstanceOf(RecursoNaoEncontradoException.class).hasMessage("Conta não encontrada.");
        assertThatThrownBy(() -> servico.exigirConta(USUARIO, "x")).isInstanceOf(RecursoNaoEncontradoException.class);
    }
}
