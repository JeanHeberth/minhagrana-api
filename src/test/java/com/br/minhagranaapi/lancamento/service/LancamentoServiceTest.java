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
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.mockito.Mockito;

/** Regras da HU-10 (MG-57): RN05 isolamento, RN07 conta arquivada, RN09 tipo da categoria e pendente (RN04). */
class LancamentoServiceTest {

    private static final Instant AGORA = Instant.parse("2026-12-08T18:00:00.123456Z");
    private static final Instant AGORA_MS = Instant.parse("2026-12-08T18:00:00.123Z");
    private static final String USUARIO = "665f1c2a9b1e8a3d4c5b6a01";
    private static final String CONTA = "665f1c2a9b1e8a3d4c5b6a10";
    private static final String CATEGORIA = "665f1c2a9b1e8a3d4c5b6a20";
    private static final String LANCAMENTO = "665f1c2a9b1e8a3d4c5b6a71";

    private final LancamentoRepository repositorio = mock(LancamentoRepository.class);
    private final TransacoesMongo transacoes = mock(TransacoesMongo.class);
    private final ContaService contas = mock(ContaService.class);
    private final CategoriaService categorias = mock(CategoriaService.class);
    private final LancamentoService servico = new LancamentoService(repositorio, contas, categorias,
            transacoes, Clock.fixed(AGORA, ZoneOffset.UTC));

    private static NovoLancamento despesa(boolean pago) {
        return new NovoLancamento(TipoLancamento.DESPESA, "  Mercado do mês ", new BigDecimal("452.37"),
                LocalDate.of(2027, 1, 10), CONTA, CATEGORIA, pago, null, null);
    }

    private static Conta nubank() {
        var conta = new Conta();
        conta.setId(CONTA);
        conta.setNome("Nubank");
        return conta;
    }

    private static Categoria mercado(TipoCategoria tipo) {
        var categoria = new Categoria();
        categoria.setId(CATEGORIA);
        categoria.setNome("Mercado");
        categoria.setTipo(tipo);
        categoria.setAtiva(true);
        return categoria;
    }

    private void cenarioValido() {
        when(categorias.exigirVisivel(USUARIO, CATEGORIA)).thenReturn(mercado(TipoCategoria.DESPESA));
        when(contas.exigirContaQueAceitaLancamentos(USUARIO, CONTA)).thenReturn(nubank());
        when(repositorio.inserir(any(Lancamento.class))).thenAnswer(chamada -> {
            Lancamento novo = chamada.getArgument(0);
            novo.setId(LANCAMENTO);
            return novo;
        });
    }

    @Test
    void criaDespesaDoUsuarioComDescricaoSemEspacosDataIsoDatasEReferencias() {
        cenarioValido();

        var criado = servico.criar(USUARIO, despesa(true));

        var lancamento = criado.lancamento();
        assertThat(lancamento.getId()).isEqualTo(LANCAMENTO);
        assertThat(lancamento.getUsuarioId()).isEqualTo(USUARIO);
        assertThat(lancamento.getContaId()).isEqualTo(CONTA);
        assertThat(lancamento.getCategoriaId()).isEqualTo(CATEGORIA);
        assertThat(lancamento.getTipo()).isEqualTo(TipoLancamento.DESPESA);
        assertThat(lancamento.getDescricao()).isEqualTo("Mercado do mês");
        assertThat(lancamento.getValor()).isEqualTo(new BigDecimal("452.37"));
        assertThat(lancamento.getData()).isEqualTo("2027-01-10");
        assertThat(lancamento.isPago()).isTrue();
        assertThat(lancamento.getObservacao()).isNull();
        assertThat(lancamento.getCriadoEm()).isEqualTo(AGORA_MS);
        assertThat(lancamento.getAtualizadoEm()).isEqualTo(AGORA_MS);
        assertThat(criado.conta()).isEqualTo(new Referencia(CONTA, "Nubank"));
        assertThat(criado.categoria()).isEqualTo(new Referencia(CATEGORIA, "Mercado"));
    }

    @Test
    void valorSempreComDuasCasasRn18() {
        cenarioValido();

        var criado = servico.criar(USUARIO, new NovoLancamento(TipoLancamento.DESPESA, "Pão", new BigDecimal("5"),
                LocalDate.of(2026, 12, 8), CONTA, CATEGORIA, true, "Padaria da esquina", null));

        assertThat(criado.lancamento().getValor()).isEqualTo(new BigDecimal("5.00"));
        assertThat(criado.lancamento().getObservacao()).isEqualTo("Padaria da esquina");
    }

    @Test
    void guardaPendenteComoNaoPago() {
        cenarioValido();

        assertThat(servico.criar(USUARIO, despesa(false)).lancamento().isPago()).isFalse();
    }

    @Test
    void categoriaDeTipoDiferenteDoLancamentoDa422Rn09() {
        cenarioValido();
        when(categorias.exigirVisivel(USUARIO, CATEGORIA)).thenReturn(mercado(TipoCategoria.RECEITA));

        assertThatThrownBy(() -> servico.criar(USUARIO, despesa(true)))
                .isInstanceOf(RegraDeNegocioException.class)
                .hasMessage("O tipo da categoria deve ser igual ao do lançamento.");
        verify(repositorio, never()).inserir(any());
    }

    @Test
    void contaArquivadaDa422Rn07() {
        cenarioValido();
        when(contas.exigirContaQueAceitaLancamentos(USUARIO, CONTA))
                .thenThrow(new RegraDeNegocioException("A conta está arquivada e não aceita lançamentos."));

        assertThatThrownBy(() -> servico.criar(USUARIO, despesa(true)))
                .isInstanceOf(RegraDeNegocioException.class)
                .hasMessage("A conta está arquivada e não aceita lançamentos.");
        verify(repositorio, never()).inserir(any());
    }

    @Test
    void contaOuCategoriaDeOutroUsuarioDa404AntesDasRegrasDeNegocio() {
        when(categorias.exigirVisivel(USUARIO, CATEGORIA))
                .thenThrow(new RecursoNaoEncontradoException("Categoria não encontrada."));
        assertThatThrownBy(() -> servico.criar(USUARIO, despesa(true)))
                .isInstanceOf(RecursoNaoEncontradoException.class);
        verify(contas, never()).exigirContaQueAceitaLancamentos(anyString(), anyString());

        Mockito.reset(categorias);
        cenarioValido();
        when(contas.exigirContaQueAceitaLancamentos(USUARIO, CONTA))
                .thenThrow(new RecursoNaoEncontradoException("Conta não encontrada."));
        assertThatThrownBy(() -> servico.criar(USUARIO, despesa(true)))
                .isInstanceOf(RecursoNaoEncontradoException.class);
        verify(repositorio, never()).inserir(any());
    }

    @Test
    void conferePropriedadeDaCategoriaEDaContaAntesDeGravar() {
        cenarioValido();

        servico.criar(USUARIO, despesa(true));

        InOrder ordem = Mockito.inOrder(categorias, contas, repositorio);
        ordem.verify(categorias).exigirVisivel(USUARIO, CATEGORIA);
        ordem.verify(contas).exigirContaQueAceitaLancamentos(USUARIO, CONTA);
        ordem.verify(repositorio).inserir(any());
    }

    @Test
    void pagaLancamentoDoUsuarioEDevolveComReferencias() {
        var pago = new Lancamento();
        pago.setId(LANCAMENTO);
        pago.setContaId(CONTA);
        pago.setCategoriaId(CATEGORIA);
        pago.setPago(true);
        when(repositorio.marcarPago(USUARIO, LANCAMENTO, null, AGORA_MS)).thenReturn(pago);
        when(contas.exigirConta(USUARIO, CONTA)).thenReturn(nubank());
        when(categorias.exigirVisivel(USUARIO, CATEGORIA)).thenReturn(mercado(TipoCategoria.DESPESA));

        var resultado = servico.pagar(USUARIO, LANCAMENTO, null);

        assertThat(resultado.lancamento().isPago()).isTrue();
        assertThat(resultado.conta()).isEqualTo(new Referencia(CONTA, "Nubank"));
        assertThat(resultado.categoria()).isEqualTo(new Referencia(CATEGORIA, "Mercado"));
    }

    @Test
    void pagarLancamentoDeOutroUsuarioOuComIdInvalidoDa404() {
        when(repositorio.marcarPago(anyString(), anyString(), any(), any())).thenReturn(null);

        assertThatThrownBy(() -> servico.pagar(USUARIO, LANCAMENTO, null))
                .isInstanceOf(RecursoNaoEncontradoException.class)
                .hasMessage("Lançamento não encontrado.");
        assertThatThrownBy(() -> servico.pagar(USUARIO, "nao-e-objectid", null))
                .isInstanceOf(RecursoNaoEncontradoException.class);
        verify(repositorio, never()).marcarPago(anyString(), Mockito.eq("nao-e-objectid"), any(), any());
    }

    @Test
    void naoUsaBuscaSeparadaAoPagar() {
        when(repositorio.marcarPago(anyString(), anyString(), any(), any())).thenReturn(null);
        when(repositorio.buscar(anyString(), anyString())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servico.pagar(USUARIO, LANCAMENTO, null)).isInstanceOf(RecursoNaoEncontradoException.class);
        verify(repositorio, never()).buscar(anyString(), anyString());
    }

    @Test
    void categoriaDesativadaDa422P2() {
        cenarioValido();
        var desativada = mercado(TipoCategoria.DESPESA);
        desativada.setAtiva(false);
        when(categorias.exigirVisivel(USUARIO, CATEGORIA)).thenReturn(desativada);

        assertThatThrownBy(() -> servico.criar(USUARIO, despesa(true)))
                .isInstanceOf(RegraDeNegocioException.class)
                .hasMessage("A categoria está desativada e não aceita lançamentos.");
        verify(repositorio, never()).inserir(any());
    }

    @Test
    void parcelamentoAindaNaoDisponivelDa422P3() {
        cenarioValido();

        assertThatThrownBy(() -> servico.criar(USUARIO, new NovoLancamento(TipoLancamento.DESPESA, "TV",
                new BigDecimal("1200"), LocalDate.of(2026, 12, 1), CONTA, CATEGORIA, true, null, 2)))
                .isInstanceOf(RegraDeNegocioException.class)
                .hasMessage("Parcelamento ainda não disponível");
        verify(repositorio, never()).inserir(any());
    }

    @Test
    void pagarComDataSubstituiADataDoLancamentoP1() {
        var pago = new Lancamento();
        pago.setId(LANCAMENTO);
        pago.setContaId(CONTA);
        pago.setCategoriaId(CATEGORIA);
        pago.setData("2026-12-15");
        when(repositorio.marcarPago(USUARIO, LANCAMENTO, "2026-12-15", AGORA_MS)).thenReturn(pago);
        when(contas.exigirConta(USUARIO, CONTA)).thenReturn(nubank());
        when(categorias.exigirVisivel(USUARIO, CATEGORIA)).thenReturn(mercado(TipoCategoria.DESPESA));

        var resultado = servico.pagar(USUARIO, LANCAMENTO, LocalDate.of(2026, 12, 15));

        assertThat(resultado.lancamento().getData()).isEqualTo("2026-12-15");
        verify(repositorio).marcarPago(USUARIO, LANCAMENTO, "2026-12-15", AGORA_MS);
    }

    @Test
    void exigirLancamentoDoUsuarioDa404ParaOutroUsuarioOuIdInvalido() {
        var existente = new Lancamento();
        when(repositorio.buscar(USUARIO, LANCAMENTO)).thenReturn(Optional.of(existente));
        assertThat(servico.exigirLancamento(USUARIO, LANCAMENTO)).isSameAs(existente);

        when(repositorio.buscar(USUARIO, CONTA)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> servico.exigirLancamento(USUARIO, CONTA))
                .isInstanceOf(RecursoNaoEncontradoException.class).hasMessage("Lançamento não encontrado.");
        assertThatThrownBy(() -> servico.exigirLancamento(USUARIO, "x")).isInstanceOf(RecursoNaoEncontradoException.class);
        verify(repositorio, never()).buscar(USUARIO, "x");
    }
}
