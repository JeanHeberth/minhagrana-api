package com.br.minhagranaapi.relatorio.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.br.minhagranaapi.categoria.domain.TipoCategoria;
import com.br.minhagranaapi.relatorio.domain.TotaisDoMes;
import com.br.minhagranaapi.relatorio.domain.TotalPorCategoria;
import com.br.minhagranaapi.relatorio.repository.RelatorioRepository;
import com.br.minhagranaapi.shared.erro.CamposInvalidosException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** HU-18 (MG-89): percentuais, evolução mensal, validações e nome do arquivo CSV. */
class RelatorioServiceTest {

    /** 01/01/2027 02:00 UTC ainda é 31/12/2026 em São Paulo. */
    private static final Instant AGORA = Instant.parse("2027-01-01T02:00:00Z");
    private static final String USUARIO = "665f1c2a9b1e8a3d4c5b6a01";
    private static final String MERCADO = "665f1c2a9b1e8a3d4c5b6a20";
    private static final String LAZER = "665f1c2a9b1e8a3d4c5b6a21";

    private final RelatorioRepository repositorio = mock(RelatorioRepository.class);
    private final RelatorioService servico = new RelatorioService(repositorio, Clock.fixed(AGORA, ZoneOffset.UTC));

    @Test
    void percentualEhValorSobreOTotalComDuasCasasHalfUp() {
        var inicio = LocalDate.of(2027, 1, 1);
        var fim = LocalDate.of(2027, 1, 31);
        when(repositorio.totaisPorCategoria(USUARIO, TipoCategoria.DESPESA, "2027-01-01", "2027-01-31"))
                .thenReturn(List.of(new TotalPorCategoria(MERCADO, new BigDecimal("200.00")),
                        new TotalPorCategoria(LAZER, new BigDecimal("100.00"))));
        when(repositorio.nomesDasCategorias(eq(USUARIO), any())).thenReturn(Map.of(MERCADO, "Mercado", LAZER, "Lazer"));

        var relatorio = servico.categorias(USUARIO, inicio, fim, TipoCategoria.DESPESA);

        assertThat(relatorio.total()).isEqualByComparingTo("300.00");
        assertThat(relatorio.total().scale()).isEqualTo(2);
        assertThat(relatorio.itens()).extracting(i -> i.categoria().nome()).containsExactly("Mercado", "Lazer");
        assertThat(relatorio.itens()).extracting(i -> i.percentual().toPlainString())
                .containsExactly("66.67", "33.33");
        assertThat(relatorio.itens()).extracting(i -> i.valor().toPlainString()).containsExactly("200.00", "100.00");
    }

    @Test
    void percentualArredondaMeioParaCima() {
        when(repositorio.totaisPorCategoria(any(), any(), any(), any()))
                .thenReturn(List.of(new TotalPorCategoria(MERCADO, new BigDecimal("1.00")),
                        new TotalPorCategoria(LAZER, new BigDecimal("7999.00"))));
        when(repositorio.nomesDasCategorias(eq(USUARIO), any())).thenReturn(Map.of(MERCADO, "A", LAZER, "B"));

        var relatorio = servico.categorias(USUARIO, LocalDate.of(2027, 1, 1), LocalDate.of(2027, 1, 31),
                TipoCategoria.RECEITA);

        // 1 / 8000 = 0,0125% e 7999 / 8000 = 99,9875%
        assertThat(relatorio.itens()).extracting(i -> i.percentual().toPlainString()).containsExactly("99.99", "0.01");
    }

    @Test
    void semLancamentosItensVaziosETotalZero() {
        when(repositorio.totaisPorCategoria(any(), any(), any(), any())).thenReturn(List.of());

        var relatorio = servico.categorias(USUARIO, LocalDate.of(2027, 1, 1), LocalDate.of(2027, 1, 31),
                TipoCategoria.DESPESA);

        assertThat(relatorio.itens()).isEmpty();
        assertThat(relatorio.total().toPlainString()).isEqualTo("0.00");
    }

    @Test
    void periodoPadraoEhOMesAtualEmSaoPauloETipoPadraoDespesa() {
        when(repositorio.totaisPorCategoria(any(), any(), any(), any())).thenReturn(List.of());

        var relatorio = servico.categorias(USUARIO, null, null, null);

        assertThat(relatorio.inicio()).isEqualTo(LocalDate.of(2026, 12, 1));
        assertThat(relatorio.fim()).isEqualTo(LocalDate.of(2026, 12, 31));
        assertThat(relatorio.tipo()).isEqualTo(TipoCategoria.DESPESA);
        verify(repositorio).totaisPorCategoria(USUARIO, TipoCategoria.DESPESA, "2026-12-01", "2026-12-31");
    }

    @Test
    void fimAnteriorAInicioEhErroNoCampoFim() {
        assertThatThrownBy(() -> servico.categorias(USUARIO, LocalDate.of(2027, 1, 10), LocalDate.of(2027, 1, 9),
                TipoCategoria.DESPESA))
                .isInstanceOfSatisfying(CamposInvalidosException.class,
                        e -> assertThat(e.erros()).extracting(c -> c.campo()).containsExactly("fim"));
        assertThatThrownBy(() -> servico.exportar(USUARIO, LocalDate.of(2027, 1, 10), LocalDate.of(2027, 1, 9)))
                .isInstanceOf(CamposInvalidosException.class);
    }

    @Test
    void evolucaoTemSeisMesesTerminandoNoMesAtualComZeroNosMesesSemMovimento() {
        when(repositorio.totaisPorMes(USUARIO, "2026-07", "2026-12")).thenReturn(List.of(
                new TotaisDoMes("2026-12", new BigDecimal("8500"), new BigDecimal("5231.9")),
                new TotaisDoMes("2026-09", new BigDecimal("100"), new BigDecimal("300"))));

        var meses = servico.evolucao(USUARIO, null);

        assertThat(meses).extracting(m -> m.mes()).containsExactly("2026-07", "2026-08", "2026-09", "2026-10",
                "2026-11", "2026-12");
        assertThat(meses.get(0).receitas().toPlainString()).isEqualTo("0.00");
        assertThat(meses.get(0).despesas().toPlainString()).isEqualTo("0.00");
        assertThat(meses.get(0).resultado().toPlainString()).isEqualTo("0.00");
        assertThat(meses.get(2).resultado().toPlainString()).isEqualTo("-200.00");
        assertThat(meses.get(5).receitas().toPlainString()).isEqualTo("8500.00");
        assertThat(meses.get(5).despesas().toPlainString()).isEqualTo("5231.90");
        assertThat(meses.get(5).resultado().toPlainString()).isEqualTo("3268.10");
    }

    @Test
    void evolucaoDeDozeMesesCruzaOAno() {
        when(repositorio.totaisPorMes(USUARIO, "2026-01", "2026-12")).thenReturn(List.of());

        var meses = servico.evolucao(USUARIO, 12);

        assertThat(meses).hasSize(12);
        assertThat(meses.get(0).mes()).isEqualTo("2026-01");
        assertThat(meses.get(11).mes()).isEqualTo("2026-12");
    }

    @Test
    void mesesDiferenteDeSeisOuDozeEhErroNoCampoMeses() {
        for (var invalido : new int[] {0, 3, 7, 13, -6}) {
            assertThatThrownBy(() -> servico.evolucao(USUARIO, invalido))
                    .isInstanceOfSatisfying(CamposInvalidosException.class,
                            e -> assertThat(e.erros()).extracting(c -> c.campo()).containsExactly("meses"));
        }
    }

    @Test
    void nomeDoArquivoNoMesmoMesUsaAnoEMes() {
        when(repositorio.lancamentosDoPeriodo(any(), any(), any())).thenReturn(List.of());

        var exportacao = servico.exportar(USUARIO, LocalDate.of(2027, 1, 5), LocalDate.of(2027, 1, 20));

        assertThat(exportacao.nomeDoArquivo()).isEqualTo("lancamentos-2027-01.csv");
        verify(repositorio).lancamentosDoPeriodo(USUARIO, "2027-01-05", "2027-01-20");
    }

    @Test
    void nomeDoArquivoQueCruzaMesesUsaAsDuasDatas() {
        when(repositorio.lancamentosDoPeriodo(any(), any(), any())).thenReturn(List.of());

        var exportacao = servico.exportar(USUARIO, LocalDate.of(2026, 12, 20), LocalDate.of(2027, 1, 5));

        assertThat(exportacao.nomeDoArquivo()).isEqualTo("lancamentos-2026-12-20_2027-01-05.csv");
    }

    @Test
    void exportacaoSemPeriodoUsaOMesAtual() {
        when(repositorio.lancamentosDoPeriodo(any(), any(), any())).thenReturn(List.of());

        var exportacao = servico.exportar(USUARIO, null, null);

        assertThat(exportacao.nomeDoArquivo()).isEqualTo("lancamentos-2026-12.csv");
        assertThat(exportacao.conteudo()).isNotEmpty();
    }
}
