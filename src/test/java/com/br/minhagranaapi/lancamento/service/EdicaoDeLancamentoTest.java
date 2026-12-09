package com.br.minhagranaapi.lancamento.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.br.minhagranaapi.categoria.domain.Categoria;
import com.br.minhagranaapi.categoria.domain.TipoCategoria;
import com.br.minhagranaapi.categoria.service.CategoriaService;
import com.br.minhagranaapi.conta.domain.Conta;
import com.br.minhagranaapi.conta.service.ContaService;
import com.br.minhagranaapi.lancamento.domain.Lancamento;
import com.br.minhagranaapi.lancamento.domain.Referencia;
import com.br.minhagranaapi.lancamento.domain.TipoLancamento;
import com.br.minhagranaapi.lancamento.repository.LancamentoRepository;
import com.br.minhagranaapi.shared.erro.RecursoNaoEncontradoException;
import com.br.minhagranaapi.shared.persistencia.TransacoesMongo;
import com.br.minhagranaapi.shared.erro.RegraDeNegocioException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mockito;

/** HU-12 (MG-65): editar e excluir lançamento do usuário; saldo recalculado pela agregação das contas (RN04). */
class EdicaoDeLancamentoTest {

    private static final Instant AGORA = Instant.parse("2026-12-08T20:00:00.456789Z");
    private static final Instant AGORA_MS = Instant.parse("2026-12-08T20:00:00.456Z");
    private static final String USUARIO = "665f1c2a9b1e8a3d4c5b6a01";
    private static final String LANCAMENTO = "665f1c2a9b1e8a3d4c5b6a71";
    private static final String CONTA_ANTIGA = "665f1c2a9b1e8a3d4c5b6a10";
    private static final String CONTA_NOVA = "665f1c2a9b1e8a3d4c5b6a11";
    private static final String CATEGORIA = "665f1c2a9b1e8a3d4c5b6a20";

    private final LancamentoRepository repositorio = mock(LancamentoRepository.class);
    private final TransacoesMongo transacoes = mock(TransacoesMongo.class);
    private final ContaService contas = mock(ContaService.class);
    private final CategoriaService categorias = mock(CategoriaService.class);
    private final LancamentoService servico = new LancamentoService(repositorio, contas, categorias,
            transacoes, Clock.fixed(AGORA, ZoneOffset.UTC));

    private static Lancamento existente() {
        var lancamento = new Lancamento();
        lancamento.setId(LANCAMENTO);
        lancamento.setUsuarioId(USUARIO);
        lancamento.setContaId(CONTA_ANTIGA);
        lancamento.setCategoriaId(CATEGORIA);
        lancamento.setTipo(TipoLancamento.DESPESA);
        lancamento.setDescricao("Mercado");
        lancamento.setValor(new BigDecimal("100.00"));
        lancamento.setData("2026-12-01");
        lancamento.setPago(false);
        lancamento.setObservacao("Original");
        lancamento.setCriadoEm(Instant.parse("2026-12-01T10:00:00Z"));
        return lancamento;
    }

    private static Conta conta(String id, String nome) {
        var conta = new Conta();
        conta.setId(id);
        conta.setNome(nome);
        return conta;
    }

    private static Categoria categoria(TipoCategoria tipo) {
        var categoria = new Categoria();
        categoria.setId(CATEGORIA);
        categoria.setNome("Mercado");
        categoria.setTipo(tipo);
        categoria.setAtiva(true);
        return categoria;
    }

    private static EdicaoDeLancamento edicao() {
        return new EdicaoDeLancamento("  Feira  ", new BigDecimal("80.5"), LocalDate.of(2026, 12, 5), CONTA_NOVA, CATEGORIA);
    }

    private void cenarioValido() {
        when(repositorio.buscar(USUARIO, LANCAMENTO)).thenReturn(Optional.of(existente()));
        when(categorias.exigirVisivel(USUARIO, CATEGORIA)).thenReturn(categoria(TipoCategoria.DESPESA));
        when(contas.exigirConta(USUARIO, CONTA_NOVA)).thenReturn(conta(CONTA_NOVA, "Inter"));
        when(repositorio.atualizar(any(Lancamento.class))).thenAnswer(chamada -> chamada.getArgument(0));
    }

    @Test
    void editaOsCamposObrigatoriosMantendoTipoDonoECriacao() {
        cenarioValido();

        var editado = servico.editar(USUARIO, LANCAMENTO, edicao());

        var gravado = ArgumentCaptor.forClass(Lancamento.class);
        verify(repositorio).atualizar(gravado.capture());
        var lancamento = gravado.getValue();
        assertThat(lancamento.getId()).isEqualTo(LANCAMENTO);
        assertThat(lancamento.getUsuarioId()).isEqualTo(USUARIO);
        assertThat(lancamento.getTipo()).isEqualTo(TipoLancamento.DESPESA);
        assertThat(lancamento.getDescricao()).isEqualTo("Feira");
        assertThat(lancamento.getValor()).isEqualTo(new BigDecimal("80.50"));
        assertThat(lancamento.getData()).isEqualTo("2026-12-05");
        assertThat(lancamento.getContaId()).isEqualTo(CONTA_NOVA);
        assertThat(lancamento.getCategoriaId()).isEqualTo(CATEGORIA);
        assertThat(lancamento.getCriadoEm()).isEqualTo(Instant.parse("2026-12-01T10:00:00Z"));
        assertThat(lancamento.getAtualizadoEm()).isEqualTo(AGORA_MS);
        assertThat(editado.conta()).isEqualTo(new Referencia(CONTA_NOVA, "Inter"));
        assertThat(editado.categoria()).isEqualTo(new Referencia(CATEGORIA, "Mercado"));
    }

    @Test
    void lancamentoDeOutroUsuarioOuIdInvalidoDa404AntesDeConferirCategoriaEConta() {
        when(repositorio.buscar(anyString(), anyString())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servico.editar(USUARIO, LANCAMENTO, edicao()))
                .isInstanceOf(RecursoNaoEncontradoException.class).hasMessage("Lançamento não encontrado.");
        assertThatThrownBy(() -> servico.editar(USUARIO, "x", edicao())).isInstanceOf(RecursoNaoEncontradoException.class);
        verify(categorias, never()).exigirVisivel(anyString(), anyString());
        verify(repositorio, never()).atualizar(any());
    }

    @Test
    void contaOuCategoriaDeOutroUsuarioDa404() {
        cenarioValido();
        when(contas.exigirConta(USUARIO, CONTA_NOVA)).thenThrow(new RecursoNaoEncontradoException("Conta não encontrada."));

        assertThatThrownBy(() -> servico.editar(USUARIO, LANCAMENTO, edicao()))
                .isInstanceOf(RecursoNaoEncontradoException.class).hasMessage("Conta não encontrada.");
        verify(repositorio, never()).atualizar(any());
    }

    @Test
    void categoriaDeTipoDiferenteDoLancamentoDa422Rn09() {
        cenarioValido();
        when(categorias.exigirVisivel(USUARIO, CATEGORIA)).thenReturn(categoria(TipoCategoria.RECEITA));

        assertThatThrownBy(() -> servico.editar(USUARIO, LANCAMENTO, edicao()))
                .isInstanceOf(RegraDeNegocioException.class)
                .hasMessage("O tipo da categoria deve ser igual ao do lançamento.");
        verify(repositorio, never()).atualizar(any());
    }

    @Test
    void conferePropriedadeDoLancamentoDaCategoriaEDaContaAntesDasRegras() {
        cenarioValido();

        servico.editar(USUARIO, LANCAMENTO, edicao());

        InOrder ordem = Mockito.inOrder(repositorio, categorias, contas);
        ordem.verify(repositorio).buscar(USUARIO, LANCAMENTO);
        ordem.verify(categorias).exigirVisivel(USUARIO, CATEGORIA);
        ordem.verify(contas).exigirConta(USUARIO, CONTA_NOVA);
        ordem.verify(repositorio).atualizar(any());
    }

    @Test
    void edicaoQueNaoEncontraMaisOLancamentoDa404() {
        cenarioValido();
        when(repositorio.atualizar(any(Lancamento.class))).thenReturn(null);

        assertThatThrownBy(() -> servico.editar(USUARIO, LANCAMENTO, edicao()))
                .isInstanceOf(RecursoNaoEncontradoException.class);
    }

    @Test
    void excluiLancamentoComumDoUsuario() {
        when(repositorio.buscar(USUARIO, LANCAMENTO)).thenReturn(Optional.of(existente()));
        when(repositorio.remover(USUARIO, LANCAMENTO)).thenReturn(true);

        servico.excluir(USUARIO, LANCAMENTO);

        verify(repositorio).remover(USUARIO, LANCAMENTO);
    }

    @Test
    void excluirLancamentoDeOutroUsuarioOuIdInvalidoDa404() {
        when(repositorio.buscar(anyString(), anyString())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servico.excluir(USUARIO, LANCAMENTO))
                .isInstanceOf(RecursoNaoEncontradoException.class).hasMessage("Lançamento não encontrado.");
        assertThatThrownBy(() -> servico.excluir(USUARIO, "x")).isInstanceOf(RecursoNaoEncontradoException.class);
        verify(repositorio, never()).buscar(USUARIO, "x");
        verify(repositorio, never()).remover(anyString(), anyString());
        verify(repositorio, never()).removerPar(anyString(), anyString());
    }

    @Test
    void detalhaLancamentoDoUsuarioComReferenciasD1() {
        when(repositorio.buscar(USUARIO, LANCAMENTO)).thenReturn(Optional.of(existente()));
        when(contas.exigirConta(USUARIO, CONTA_ANTIGA)).thenReturn(conta(CONTA_ANTIGA, "Nubank"));
        when(categorias.exigirVisivel(USUARIO, CATEGORIA)).thenReturn(categoria(TipoCategoria.DESPESA));

        var detalhe = servico.detalharLancamento(USUARIO, LANCAMENTO);

        assertThat(detalhe.lancamento().getDescricao()).isEqualTo("Mercado");
        assertThat(detalhe.conta()).isEqualTo(new Referencia(CONTA_ANTIGA, "Nubank"));
        assertThat(detalhe.categoria()).isEqualTo(new Referencia(CATEGORIA, "Mercado"));
    }

    @Test
    void detalharDeOutroUsuarioOuIdInvalidoDa404D1() {
        when(repositorio.buscar(anyString(), anyString())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servico.detalharLancamento(USUARIO, LANCAMENTO))
                .isInstanceOf(RecursoNaoEncontradoException.class);
        assertThatThrownBy(() -> servico.detalharLancamento(USUARIO, "x")).isInstanceOf(RecursoNaoEncontradoException.class);
    }

    @Test
    void moverParaContaArquivadaDa422D2() {
        cenarioValido();
        var arquivada = conta(CONTA_NOVA, "Antiga");
        arquivada.setArquivada(true);
        when(contas.exigirConta(USUARIO, CONTA_NOVA)).thenReturn(arquivada);

        assertThatThrownBy(() -> servico.editar(USUARIO, LANCAMENTO, edicao()))
                .isInstanceOf(RegraDeNegocioException.class)
                .hasMessage("A conta está arquivada e não aceita lançamentos.");
        verify(repositorio, never()).atualizar(any());
    }

    @Test
    void editarNaMesmaContaArquivadaEhPermitidoD2() {
        cenarioValido();
        var arquivada = conta(CONTA_ANTIGA, "Antiga");
        arquivada.setArquivada(true);
        when(contas.exigirConta(USUARIO, CONTA_ANTIGA)).thenReturn(arquivada);

        var editado = servico.editar(USUARIO, LANCAMENTO,
                new EdicaoDeLancamento("Feira", new BigDecimal("80"), LocalDate.of(2026, 12, 5), CONTA_ANTIGA, CATEGORIA));

        assertThat(editado.lancamento().getContaId()).isEqualTo(CONTA_ANTIGA);
    }

    @Test
    void trocarParaCategoriaDesativadaDa422EManterAJaDesativadaEhPermitidoD3() {
        cenarioValido();
        var desativada = categoria(TipoCategoria.DESPESA);
        desativada.setAtiva(false);
        when(categorias.exigirVisivel(USUARIO, CATEGORIA)).thenReturn(desativada);
        assertThat(servico.editar(USUARIO, LANCAMENTO, edicao()).categoria().id()).isEqualTo(CATEGORIA);

        var outra = categoria(TipoCategoria.DESPESA);
        outra.setId("665f1c2a9b1e8a3d4c5b6a21");
        outra.setAtiva(false);
        when(categorias.exigirVisivel(USUARIO, "665f1c2a9b1e8a3d4c5b6a21")).thenReturn(outra);
        assertThatThrownBy(() -> servico.editar(USUARIO, LANCAMENTO, new EdicaoDeLancamento("Feira", BigDecimal.TEN,
                LocalDate.of(2026, 12, 5), CONTA_NOVA, "665f1c2a9b1e8a3d4c5b6a21")))
                .isInstanceOf(RegraDeNegocioException.class)
                .hasMessage("A categoria está desativada e não aceita lançamentos.");
    }

    @Test
    void pagoEObservacaoAusentesMantemOValorAtualD4() {
        cenarioValido();

        var editado = servico.editar(USUARIO, LANCAMENTO, edicao());

        assertThat(editado.lancamento().isPago()).isFalse();
        assertThat(editado.lancamento().getObservacao()).isEqualTo("Original");
    }

    @Test
    void pagoEObservacaoInformadosSubstituemEObservacaoNulaLimpaD4() {
        cenarioValido();

        var comValores = servico.editar(USUARIO, LANCAMENTO, new EdicaoDeLancamento("Feira", BigDecimal.TEN,
                LocalDate.of(2026, 12, 5), CONTA_NOVA, CATEGORIA, true, true, "Nova"));
        assertThat(comValores.lancamento().isPago()).isTrue();
        assertThat(comValores.lancamento().getObservacao()).isEqualTo("Nova");

        var limpa = servico.editar(USUARIO, LANCAMENTO, new EdicaoDeLancamento("Feira", BigDecimal.TEN,
                LocalDate.of(2026, 12, 5), CONTA_NOVA, CATEGORIA, null, true, null));
        assertThat(limpa.lancamento().getObservacao()).isNull();
    }

    @Test
    void ladoDeTransferenciaNaoEhEditadoPorAquiD5() {
        cenarioValido();
        var saida = existente();
        saida.setTipo(TipoLancamento.TRANSFERENCIA_SAIDA);
        saida.setCategoriaId(null);
        when(repositorio.buscar(USUARIO, LANCAMENTO)).thenReturn(Optional.of(saida));

        assertThatThrownBy(() -> servico.editar(USUARIO, LANCAMENTO, edicao()))
                .isInstanceOf(RegraDeNegocioException.class)
                .hasMessage("Lados de transferência não são editados por aqui.");
        verify(repositorio, never()).atualizar(any());
    }

    private static final String PAR = "665f1c2a9b1e8a3d4c5b6a90";

    private void ladoDeTransferencia(TipoLancamento tipo) {
        var lado = existente();
        lado.setTipo(tipo);
        lado.setCategoriaId(null);
        lado.setTransferenciaId(PAR);
        when(repositorio.buscar(USUARIO, LANCAMENTO)).thenReturn(Optional.of(lado));
    }

    @Test
    @SuppressWarnings("unchecked")
    void excluirUmLadoDeTransferenciaExcluiOsDoisNumaTransacaoD7() {
        when(transacoes.executar(any())).thenAnswer(chamada -> ((Supplier<Object>) chamada.getArgument(0)).get());
        when(repositorio.removerPar(USUARIO, PAR)).thenReturn(2L);

        for (var tipo : List.of(TipoLancamento.TRANSFERENCIA_SAIDA, TipoLancamento.TRANSFERENCIA_ENTRADA)) {
            ladoDeTransferencia(tipo);
            servico.excluir(USUARIO, LANCAMENTO);
        }

        verify(transacoes, Mockito.times(2)).executar(any());
        verify(repositorio, Mockito.times(2)).removerPar(USUARIO, PAR);
        verify(repositorio, never()).remover(anyString(), anyString());
    }

    @Test
    @SuppressWarnings("unchecked")
    void paresNaoEncontradosNaExclusaoDa404D7() {
        when(transacoes.executar(any())).thenAnswer(chamada -> ((Supplier<Object>) chamada.getArgument(0)).get());
        ladoDeTransferencia(TipoLancamento.TRANSFERENCIA_SAIDA);
        when(repositorio.removerPar(USUARIO, PAR)).thenReturn(0L);

        assertThatThrownBy(() -> servico.excluir(USUARIO, LANCAMENTO)).isInstanceOf(RecursoNaoEncontradoException.class);
    }

    @Test
    void ladoDeTransferenciaDeOutroUsuarioDa404SemExcluirNadaD7() {
        when(repositorio.buscar(anyString(), anyString())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servico.excluir(USUARIO, LANCAMENTO)).isInstanceOf(RecursoNaoEncontradoException.class);
        verify(repositorio, never()).removerPar(anyString(), anyString());
        verify(transacoes, never()).executar(any());
    }
}
