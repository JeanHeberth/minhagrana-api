package com.br.minhagranaapi.lancamento.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.br.minhagranaapi.categoria.service.CategoriaService;
import com.br.minhagranaapi.conta.service.ContaService;
import com.br.minhagranaapi.lancamento.domain.Lancamento;
import com.br.minhagranaapi.lancamento.domain.Ordenacao;
import com.br.minhagranaapi.lancamento.domain.PeriodoEFiltros;
import com.br.minhagranaapi.lancamento.domain.Referencia;
import com.br.minhagranaapi.lancamento.domain.TipoLancamento;
import com.br.minhagranaapi.lancamento.domain.Totais;
import com.br.minhagranaapi.lancamento.repository.LancamentoRepository;
import com.br.minhagranaapi.shared.erro.CamposInvalidosException;
import com.br.minhagranaapi.shared.erro.CamposInvalidosException.CampoInvalido;
import com.br.minhagranaapi.shared.persistencia.TransacoesMongo;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** HU-11 (MG-61): período padrão no mês atual, filtros combinados, paginação e início depois do fim → 400. */
class ListagemDeLancamentosTest {

    private static final String USUARIO = "665f1c2a9b1e8a3d4c5b6a01";
    private static final String CONTA = "665f1c2a9b1e8a3d4c5b6a10";
    private static final String CATEGORIA = "665f1c2a9b1e8a3d4c5b6a20";

    /** 01/01/2027 02:00 UTC ainda é 31/12/2026 em São Paulo: o mês atual é dezembro de 2026. */
    private final Clock relogio = Clock.fixed(Instant.parse("2027-01-01T02:00:00Z"), ZoneOffset.UTC);
    private final LancamentoRepository repositorio = mock(LancamentoRepository.class);
    private final LancamentoService servico = new LancamentoService(repositorio, mock(ContaService.class),
            mock(CategoriaService.class), mock(TransacoesMongo.class), relogio);

    @org.junit.jupiter.api.BeforeEach
    void somaVaziaPorPadrao() {
        when(repositorio.somar(anyString(), any())).thenReturn(new BigDecimal[] {BigDecimal.ZERO, BigDecimal.ZERO});
    }

    private static FiltroDeLancamentos semFiltros() {
        return new FiltroDeLancamentos(null, null, null, null, null, null, null);
    }

    private static Lancamento lancamento(String id, String categoriaId) {
        var lancamento = new Lancamento();
        lancamento.setId(id);
        lancamento.setContaId(CONTA);
        lancamento.setCategoriaId(categoriaId);
        lancamento.setTipo(TipoLancamento.DESPESA);
        return lancamento;
    }

    @Test
    void semFiltrosUsaOMesAtualDeSaoPauloEAOrdemEOTamanhoRecebidos() {
        var esperado = new PeriodoEFiltros("2026-12-01", "2026-12-31", null, null, null, null, null);
        when(repositorio.listar(USUARIO, esperado, Ordenacao.DATA_DESC, 0, 20)).thenReturn(List.of());

        var pagina = servico.listar(USUARIO, semFiltros(), Ordenacao.DATA_DESC, 0, 20);

        assertThat(pagina.content()).isEmpty();
        assertThat(pagina.page()).isZero();
        assertThat(pagina.size()).isEqualTo(20);
        assertThat(pagina.totalElements()).isZero();
        assertThat(pagina.totalPages()).isZero();
        verify(repositorio).listar(USUARIO, esperado, Ordenacao.DATA_DESC, 0, 20);
    }

    @Test
    void repassaOsFiltrosCombinadosComBuscaSemEspacos() {
        var filtro = new FiltroDeLancamentos(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 12, 31), CONTA, CATEGORIA,
                TipoLancamento.DESPESA, false, "  mercado ");
        var esperado = new PeriodoEFiltros("2026-10-01", "2026-12-31", CONTA, CATEGORIA, TipoLancamento.DESPESA, false,
                "mercado");

        servico.listar(USUARIO, filtro, Ordenacao.VALOR_ASC, 2, 5);

        verify(repositorio).listar(USUARIO, esperado, Ordenacao.VALOR_ASC, 2, 5);
        verify(repositorio).contar(USUARIO, esperado);
    }

    @Test
    void buscaEmBrancoNaoFiltra() {
        servico.listar(USUARIO, new FiltroDeLancamentos(null, null, null, null, null, null, "   "),
                Ordenacao.DATA_DESC, 0, 20);

        verify(repositorio).contar(USUARIO, new PeriodoEFiltros("2026-12-01", "2026-12-31", null, null, null, null, null));
    }

    @Test
    void soInicioUsaOFimDoMesAtualESoFimUsaOInicioDoMesAtual() {
        servico.listar(USUARIO, new FiltroDeLancamentos(LocalDate.of(2026, 7, 1), null, null, null, null, null, null),
                Ordenacao.DATA_DESC, 0, 20);
        verify(repositorio).contar(USUARIO, new PeriodoEFiltros("2026-07-01", "2026-12-31", null, null, null, null, null));

        servico.listar(USUARIO, new FiltroDeLancamentos(null, LocalDate.of(2026, 12, 15), null, null, null, null, null),
                Ordenacao.DATA_DESC, 0, 20);
        verify(repositorio).contar(USUARIO, new PeriodoEFiltros("2026-12-01", "2026-12-15", null, null, null, null, null));
    }

    @Test
    void inicioDepoisDoFimDa400NoCampoFim() {
        var filtro = new FiltroDeLancamentos(LocalDate.of(2026, 12, 2), LocalDate.of(2026, 12, 1), null, null, null,
                null, null);

        assertThatThrownBy(() -> servico.listar(USUARIO, filtro, Ordenacao.DATA_DESC, 0, 20))
                .isInstanceOfSatisfying(CamposInvalidosException.class, erro -> assertThat(erro.erros())
                        .containsExactly(new CampoInvalido("fim", "não pode ser anterior a inicio")));
        verify(repositorio, never()).listar(anyString(), any(), any(), anyInt(), anyInt());

        var soInicioNoFuturo = new FiltroDeLancamentos(LocalDate.of(2027, 2, 1), null, null, null, null, null, null);
        assertThatThrownBy(() -> servico.listar(USUARIO, soInicioNoFuturo, Ordenacao.DATA_DESC, 0, 20))
                .isInstanceOf(CamposInvalidosException.class);
    }

    @Test
    void mesmoDiaNoInicioENoFimEhValido() {
        var dia = LocalDate.of(2026, 12, 10);

        servico.listar(USUARIO, new FiltroDeLancamentos(dia, dia, null, null, null, null, null), Ordenacao.DATA_DESC, 0, 20);

        verify(repositorio).contar(USUARIO, new PeriodoEFiltros("2026-12-10", "2026-12-10", null, null, null, null, null));
    }

    @Test
    void calculaTotalDePaginasEMontaAsReferenciasDeContaECategoria() {
        var filtros = new PeriodoEFiltros("2026-12-01", "2026-12-31", null, null, null, null, null);
        when(repositorio.contar(USUARIO, filtros)).thenReturn(41L);
        when(repositorio.listar(USUARIO, filtros, Ordenacao.DATA_DESC, 2, 20))
                .thenReturn(List.of(lancamento("665f1c2a9b1e8a3d4c5b6a71", CATEGORIA),
                        lancamento("665f1c2a9b1e8a3d4c5b6a72", null)));
        when(repositorio.nomesDasContas(eq(USUARIO), anyCollection())).thenReturn(Map.of(CONTA, "Nubank"));
        when(repositorio.nomesDasCategorias(eq(USUARIO), anyCollection())).thenReturn(Map.of(CATEGORIA, "Mercado"));

        var pagina = servico.listar(USUARIO, semFiltros(), Ordenacao.DATA_DESC, 2, 20);

        assertThat(pagina.totalElements()).isEqualTo(41);
        assertThat(pagina.totalPages()).isEqualTo(3);
        assertThat(pagina.page()).isEqualTo(2);
        assertThat(pagina.content()).hasSize(2);
        assertThat(pagina.content().get(0).conta()).isEqualTo(new Referencia(CONTA, "Nubank"));
        assertThat(pagina.content().get(0).categoria()).isEqualTo(new Referencia(CATEGORIA, "Mercado"));
        assertThat(pagina.content().get(1).categoria()).isNull();
    }

    @Test
    void totaisSeguemOFiltroComResultadoEDuasCasasP1() {
        var filtros = new PeriodoEFiltros("2026-12-01", "2026-12-31", null, null, null, true, null);
        when(repositorio.somar(USUARIO, filtros)).thenReturn(new BigDecimal[] {new BigDecimal("100.5"),
                new BigDecimal("30.25")});

        var totais = servico.listar(USUARIO, new FiltroDeLancamentos(null, null, null, null, null, true, null),
                Ordenacao.DATA_DESC, 0, 20).totais();

        assertThat(totais).isEqualTo(new Totais(new BigDecimal("100.50"), new BigDecimal("30.25"),
                new BigDecimal("70.25")));
    }

    @Test
    void semLancamentosNoFiltroOsTotaisSaoZeroP2() {
        when(repositorio.somar(eq(USUARIO), any())).thenReturn(new BigDecimal[] {BigDecimal.ZERO, BigDecimal.ZERO});

        var totais = servico.listar(USUARIO, new FiltroDeLancamentos(null, null, CONTA, null, null, null, null),
                Ordenacao.DATA_DESC, 0, 20).totais();

        assertThat(totais).isEqualTo(new Totais(new BigDecimal("0.00"), new BigDecimal("0.00"), new BigDecimal("0.00")));
    }

    @Test
    void ultimosDoMesBuscaMovimentoDoMesComLimiteEMontaOsNomes() {
        var lancamento = lancamento("l1", CATEGORIA);
        when(repositorio.ultimosDoMovimento(USUARIO, "2026-12-01", "2026-12-31", 5)).thenReturn(List.of(lancamento));
        when(repositorio.nomesDasContas(eq(USUARIO), anyCollection())).thenReturn(Map.of(CONTA, "Nubank"));
        when(repositorio.nomesDasCategorias(eq(USUARIO), anyCollection())).thenReturn(Map.of(CATEGORIA, "Mercado"));

        var ultimos = servico.ultimosDoMes(USUARIO, java.time.YearMonth.of(2026, 12), 5);

        assertThat(ultimos).hasSize(1);
        assertThat(ultimos.get(0).lancamento().getId()).isEqualTo("l1");
        assertThat(ultimos.get(0).conta()).isEqualTo(new Referencia(CONTA, "Nubank"));
        assertThat(ultimos.get(0).categoria()).isEqualTo(new Referencia(CATEGORIA, "Mercado"));
    }

    @Test
    void ultimosDoMesSemCategoriaDeixaACategoriaNula() {
        when(repositorio.ultimosDoMovimento(USUARIO, "2026-12-01", "2026-12-31", 5))
                .thenReturn(List.of(lancamento("l1", null)));
        when(repositorio.nomesDasContas(eq(USUARIO), anyCollection())).thenReturn(Map.of(CONTA, "Nubank"));

        var ultimos = servico.ultimosDoMes(USUARIO, java.time.YearMonth.of(2026, 12), 5);

        assertThat(ultimos.get(0).categoria()).isNull();
    }
}
