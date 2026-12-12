package com.br.minhagranaapi.relatorio.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.br.minhagranaapi.categoria.domain.TipoCategoria;
import com.br.minhagranaapi.conta.domain.Conta;
import com.br.minhagranaapi.conta.domain.ContaComSaldo;
import com.br.minhagranaapi.conta.service.ContaService;
import com.br.minhagranaapi.lancamento.domain.Lancamento;
import com.br.minhagranaapi.lancamento.domain.LancamentoDetalhado;
import com.br.minhagranaapi.lancamento.domain.Referencia;
import com.br.minhagranaapi.lancamento.service.LancamentoService;
import com.br.minhagranaapi.orcamento.domain.Orcamento;
import com.br.minhagranaapi.orcamento.domain.OrcamentoComGasto;
import com.br.minhagranaapi.orcamento.domain.StatusOrcamento;
import com.br.minhagranaapi.orcamento.service.OrcamentoService;
import com.br.minhagranaapi.relatorio.domain.TotaisDoMes;
import com.br.minhagranaapi.relatorio.repository.RelatorioRepository;
import com.br.minhagranaapi.shared.erro.CamposInvalidosException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;

/** HU-17 (MG-85), decisões D1 a D7 do PO: totais, saldo, despesas por categoria, últimos 5 e alertas. */
class DashboardServiceTest {

    private static final String USUARIO = "665f1c2a9b1e8a3d4c5b6a01";
    private static final YearMonth DEZEMBRO = YearMonth.of(2026, 12);

    /** 01/01/2027 02:00 UTC ainda é 31/12/2026 em São Paulo: o mês atual é dezembro de 2026. */
    private final Clock relogio = Clock.fixed(Instant.parse("2027-01-01T02:00:00Z"), ZoneOffset.UTC);
    private final RelatorioService relatorios = mock(RelatorioService.class);
    private final RelatorioRepository repositorio = mock(RelatorioRepository.class);
    private final ContaService contas = mock(ContaService.class);
    private final OrcamentoService orcamentos = mock(OrcamentoService.class);
    private final LancamentoService lancamentos = mock(LancamentoService.class);
    private final DashboardService servico = new DashboardService(relatorios, repositorio, contas, orcamentos,
            lancamentos, relogio);

    @org.junit.jupiter.api.BeforeEach
    void semDadosPorPadrao() {
        when(relatorios.categorias(eq(USUARIO), any(), any(), eq(TipoCategoria.DESPESA))).thenAnswer(
                chamada -> new RelatorioDeCategorias(chamada.getArgument(1), chamada.getArgument(2),
                        TipoCategoria.DESPESA, BigDecimal.ZERO.setScale(2), List.of()));
    }

    private static ContaComSaldo conta(String saldo) {
        return new ContaComSaldo(new Conta(), new BigDecimal(saldo));
    }

    private static OrcamentoComGasto orcamento(String categoria, String limite, String gasto) {
        var orcamento = new Orcamento();
        orcamento.setValorLimite(new BigDecimal(limite));
        orcamento.setMes("2026-12");
        return OrcamentoComGasto.de(orcamento, new Referencia("id-" + categoria, categoria), new BigDecimal(gasto));
    }

    @Test
    void mesAusenteUsaOMesAtualDeSaoPaulo() {
        var dashboard = servico.obter(USUARIO, null);

        assertThat(dashboard.mes()).isEqualTo("2026-12");
        verify(repositorio).totaisPorMes(USUARIO, "2026-12", "2026-12");
        verify(relatorios).categorias(USUARIO, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31),
                TipoCategoria.DESPESA);
        verify(lancamentos).ultimosDoMes(USUARIO, DEZEMBRO, 5);
        verify(orcamentos).listar(USUARIO, "2026-12");
    }

    @Test
    void mesInformadoEhUsadoNasConsultas() {
        var dashboard = servico.obter(USUARIO, "2027-02");

        assertThat(dashboard.mes()).isEqualTo("2027-02");
        verify(relatorios).categorias(USUARIO, LocalDate.of(2027, 2, 1), LocalDate.of(2027, 2, 28),
                TipoCategoria.DESPESA);
        verify(lancamentos).ultimosDoMes(USUARIO, YearMonth.of(2027, 2), 5);
    }

    @Test
    void mesInvalidoLancaCamposInvalidosNoCampoMes() {
        assertThatThrownBy(() -> servico.obter(USUARIO, "2027-13"))
                .isInstanceOfSatisfying(CamposInvalidosException.class,
                        e -> assertThat(e.erros()).extracting(c -> c.campo()).containsExactly("mes"));
    }

    @Test
    void receitasDespesasEResultadoSaemDosTotaisPagosDoMesComDuasCasas() {
        when(repositorio.totaisPorMes(USUARIO, "2026-12", "2026-12")).thenReturn(
                List.of(new TotaisDoMes("2026-12", new BigDecimal("8500"), new BigDecimal("5231.9"))));

        var dashboard = servico.obter(USUARIO, "2026-12");

        assertThat(dashboard.receitas().toPlainString()).isEqualTo("8500.00");
        assertThat(dashboard.despesas().toPlainString()).isEqualTo("5231.90");
        assertThat(dashboard.resultado().toPlainString()).isEqualTo("3268.10");
    }

    @Test
    void mesSemMovimentoTemZerosListasVaziasESaldoAtual() {
        when(contas.listar(USUARIO, false)).thenReturn(List.of(conta("100.5"), conta("-20.25")));

        var dashboard = servico.obter(USUARIO, "2026-12");

        assertThat(dashboard.receitas().toPlainString()).isEqualTo("0.00");
        assertThat(dashboard.despesas().toPlainString()).isEqualTo("0.00");
        assertThat(dashboard.resultado().toPlainString()).isEqualTo("0.00");
        assertThat(dashboard.despesasPorCategoria()).isEmpty();
        assertThat(dashboard.ultimosLancamentos()).isEmpty();
        assertThat(dashboard.alertas()).isEmpty();
        assertThat(dashboard.saldoTotal().toPlainString()).isEqualTo("80.25");
    }

    @Test
    void saldoTotalSomaSoContasNaoArquivadasIndependenteDoMes() {
        when(contas.listar(USUARIO, false)).thenReturn(List.of(conta("1000"), conta("250.10")));

        assertThat(servico.obter(USUARIO, "2020-01").saldoTotal().toPlainString()).isEqualTo("1250.10");
        verify(contas).listar(USUARIO, false);
    }

    @Test
    void despesasPorCategoriaVemDoRelatorioDeDespesasPagas() {
        var item = new RelatorioDeCategorias.Item(new Referencia("c1", "Mercado"), new BigDecimal("1142.37"),
                new BigDecimal("21.83"));
        when(relatorios.categorias(USUARIO, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31),
                TipoCategoria.DESPESA)).thenReturn(new RelatorioDeCategorias(LocalDate.of(2026, 12, 1),
                        LocalDate.of(2026, 12, 31), TipoCategoria.DESPESA, new BigDecimal("5231.90"), List.of(item)));

        assertThat(servico.obter(USUARIO, "2026-12").despesasPorCategoria()).containsExactly(item);
    }

    @Test
    void ultimosLancamentosSaoOsDoMesLimitadosACinco() {
        var detalhado = new LancamentoDetalhado(new Lancamento(), new Referencia("a", "Nubank"), null);
        when(lancamentos.ultimosDoMes(USUARIO, DEZEMBRO, 5)).thenReturn(List.of(detalhado));

        assertThat(servico.obter(USUARIO, "2026-12").ultimosLancamentos()).containsExactly(detalhado);
    }

    @Test
    void alertasTraemSoAtencaoEEstouradoPorPercentualDecrescenteEDesempatePeloNome() {
        var ok = orcamento("Saude", "100", "79.99");
        var atencaoB = orcamento("Bares", "100", "80");
        var atencaoA = orcamento("Academia", "100", "80");
        var estourado = orcamento("Moradia", "100", "150");
        when(orcamentos.listar(USUARIO, "2026-12")).thenReturn(List.of(ok, atencaoB, estourado, atencaoA));

        var alertas = servico.obter(USUARIO, "2026-12").alertas();

        assertThat(ok.status()).isEqualTo(StatusOrcamento.OK);
        assertThat(alertas).extracting(a -> a.categoria().nome()).containsExactly("Moradia", "Academia", "Bares");
        assertThat(alertas).extracting(OrcamentoComGasto::status)
                .containsExactly(StatusOrcamento.ESTOURADO, StatusOrcamento.ATENCAO, StatusOrcamento.ATENCAO);
    }
}
