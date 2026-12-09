package com.br.minhagranaapi.lancamento.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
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
import com.br.minhagranaapi.lancamento.domain.EscopoDaExclusao;
import com.br.minhagranaapi.lancamento.domain.Lancamento;
import com.br.minhagranaapi.lancamento.domain.Parcelamento;
import com.br.minhagranaapi.lancamento.domain.TipoLancamento;
import com.br.minhagranaapi.lancamento.repository.LancamentoRepository;
import com.br.minhagranaapi.shared.erro.CamposInvalidosException;
import com.br.minhagranaapi.shared.persistencia.TransacoesMongo;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** HU-14 Lançamento parcelado (MG-73): RN11, RN14 em todas as parcelas e exclusão por escopo. */
class ParcelamentoServiceTest {

    private static final Instant AGORA = Instant.parse("2026-12-08T18:00:00Z");
    private static final String USUARIO = "665f1c2a9b1e8a3d4c5b6a01";
    private static final String CONTA = "665f1c2a9b1e8a3d4c5b6a10";
    private static final String CATEGORIA = "665f1c2a9b1e8a3d4c5b6a20";
    private static final String GRUPO = "665f1c2a9b1e8a3d4c5b6a99";

    private final LancamentoRepository repositorio = mock(LancamentoRepository.class);
    private final TransacoesMongo transacoes = mock(TransacoesMongo.class);
    private final ContaService contas = mock(ContaService.class);
    private final CategoriaService categorias = mock(CategoriaService.class);
    private final LancamentoService servico = new LancamentoService(repositorio, contas, categorias, transacoes,
            Clock.fixed(AGORA, ZoneOffset.UTC));

    @BeforeEach
    @SuppressWarnings("unchecked")
    void preparar() {
        when(transacoes.executar(any())).thenAnswer(chamada -> ((Supplier<Object>) chamada.getArgument(0)).get());
        when(repositorio.inserirTodos(any())).thenAnswer(chamada -> {
            List<Lancamento> lote = chamada.getArgument(0);
            for (var i = 0; i < lote.size(); i++) {
                lote.get(i).setId("665f1c2a9b1e8a3d4c5b6b0" + i);
            }
            return lote;
        });
    }

    private void categoriaDe(TipoCategoria tipo) {
        var categoria = new Categoria();
        categoria.setId(CATEGORIA);
        categoria.setNome("Compras");
        categoria.setTipo(tipo);
        categoria.setAtiva(true);
        when(categorias.exigirVisivel(USUARIO, CATEGORIA)).thenReturn(categoria);
        var conta = new Conta();
        conta.setId(CONTA);
        conta.setNome("Nubank");
        when(contas.exigirContaQueAceitaLancamentos(USUARIO, CONTA)).thenReturn(conta);
    }

    private static NovoLancamento compra(String descricao, String valor, LocalDate data, boolean pago,
            String observacao, int parcelas) {
        return new NovoLancamento(TipoLancamento.DESPESA, descricao, new BigDecimal(valor), data, CONTA, CATEGORIA,
                pago, observacao, parcelas);
    }

    @SuppressWarnings("unchecked")
    private List<Lancamento> gravadas() {
        var lote = org.mockito.ArgumentCaptor.forClass(List.class);
        verify(repositorio).inserirTodos(lote.capture());
        return (List<Lancamento>) lote.getValue();
    }

    @Test
    void tresParcelasDe100DaoCentavosRestantesNaUltimaRn11() {
        categoriaDe(TipoCategoria.DESPESA);

        var criado = servico.criar(USUARIO, compra("Compra", "100", LocalDate.of(2026, 12, 10), true, null, 3));

        var parcelas = gravadas();
        assertThat(parcelas).extracting(Lancamento::getValor)
                .containsExactly(new BigDecimal("33.33"), new BigDecimal("33.33"), new BigDecimal("33.34"));
        assertThat(parcelas).extracting(Lancamento::getDescricao)
                .containsExactly("Compra (1/3)", "Compra (2/3)", "Compra (3/3)");
        assertThat(parcelas).extracting(Lancamento::getData).containsExactly("2026-12-10", "2027-01-10", "2027-02-10");
        var grupo = parcelas.get(0).getParcelamento().grupoId();
        assertThat(parcelas).extracting(Lancamento::getParcelamento)
                .containsExactly(new Parcelamento(grupo, 1, 3), new Parcelamento(grupo, 2, 3),
                        new Parcelamento(grupo, 3, 3));
        assertThat(criado.lancamento()).isSameAs(parcelas.get(0));
    }

    @Test
    void primeiraParcelaSegueOPagoAsDemaisFicamPendentesEAObservacaoVaiParaTodas() {
        categoriaDe(TipoCategoria.DESPESA);

        servico.criar(USUARIO, compra("TV", "300", LocalDate.of(2026, 12, 10), true, "x", 3));

        var parcelas = gravadas();
        assertThat(parcelas).extracting(Lancamento::isPago).containsExactly(true, false, false);
        assertThat(parcelas).extracting(Lancamento::getObservacao).containsOnly("x");
    }

    @Test
    void comPagoFalsoTodasFicamPendentes() {
        categoriaDe(TipoCategoria.DESPESA);

        servico.criar(USUARIO, compra("TV", "300", LocalDate.of(2026, 12, 10), false, null, 3));

        assertThat(gravadas()).extracting(Lancamento::isPago).containsOnly(false);
    }

    @Test
    void dataDaParcelaPartesDaDataOriginalComUltimoDiaDoMesQ1() {
        categoriaDe(TipoCategoria.DESPESA);

        servico.criar(USUARIO, compra("Compra", "100", LocalDate.of(2027, 1, 31), true, null, 4));

        assertThat(gravadas()).extracting(Lancamento::getData)
                .containsExactly("2027-01-31", "2027-02-28", "2027-03-31", "2027-04-30");
    }

    @Test
    void ultimaParcelaAlemDeHojeMais5AnosDa400NoCampoDataENadaECriado() {
        categoriaDe(TipoCategoria.DESPESA);

        assertThatThrownBy(() -> servico.criar(USUARIO,
                compra("Compra", "100", LocalDate.of(2031, 11, 1), true, null, 3)))
                .isInstanceOfSatisfying(CamposInvalidosException.class,
                        erro -> assertThat(erro.erros()).extracting(CamposInvalidosException.CampoInvalido::campo)
                                .containsExactly("data"));
        verify(repositorio, never()).inserirTodos(any());
    }

    @Test
    void valorTotalMenorQueNCentavosDa400NoCampoValorQ2() {
        categoriaDe(TipoCategoria.DESPESA);

        assertThatThrownBy(() -> servico.criar(USUARIO,
                compra("Compra", "0.05", LocalDate.of(2026, 12, 10), true, null, 10)))
                .isInstanceOfSatisfying(CamposInvalidosException.class,
                        erro -> assertThat(erro.erros()).extracting(CamposInvalidosException.CampoInvalido::campo)
                                .containsExactly("valor"));
        verify(repositorio, never()).inserirTodos(any());
    }

    @Test
    void valorDe10CentavosEmDezParcelasDaDezParcelasDe1Centavo() {
        categoriaDe(TipoCategoria.DESPESA);

        servico.criar(USUARIO, compra("Compra", "0.10", LocalDate.of(2026, 12, 10), true, null, 10));

        assertThat(gravadas()).extracting(Lancamento::getValor).containsOnly(new BigDecimal("0.01")).hasSize(10);
    }

    @Test
    void descricaoFinalDeCadaParcelaCabeEm120CaracteresQ4() {
        categoriaDe(TipoCategoria.DESPESA);

        servico.criar(USUARIO, compra("a".repeat(114), "100", LocalDate.of(2026, 12, 10), true, null, 3));

        assertThat(gravadas()).extracting(parcela -> parcela.getDescricao().length()).containsOnly(120);
    }

    @Test
    void descricaoQueEstouraOLimiteComOSufixoDa400NoCampoDescricao() {
        categoriaDe(TipoCategoria.DESPESA);

        assertThatThrownBy(() -> servico.criar(USUARIO,
                compra("a".repeat(115), "100", LocalDate.of(2026, 12, 10), true, null, 3)))
                .isInstanceOfSatisfying(CamposInvalidosException.class,
                        erro -> assertThat(erro.erros()).extracting(CamposInvalidosException.CampoInvalido::campo)
                                .containsExactly("descricao"));
        assertThatThrownBy(() -> servico.criar(USUARIO,
                compra("a".repeat(113), "100", LocalDate.of(2026, 12, 10), true, null, 10)))
                .isInstanceOf(CamposInvalidosException.class);
        verify(repositorio, never()).inserirTodos(any());
    }

    @Test
    void receitaTambemPodeSerParcelada() {
        categoriaDe(TipoCategoria.RECEITA);

        servico.criar(USUARIO, new NovoLancamento(TipoLancamento.RECEITA, "Venda", new BigDecimal("90"),
                LocalDate.of(2026, 12, 10), CONTA, CATEGORIA, true, null, 3));

        assertThat(gravadas()).extracting(Lancamento::getTipo).containsOnly(TipoLancamento.RECEITA).hasSize(3);
    }

    private static Lancamento parcela(int numero) {
        var lancamento = new Lancamento();
        lancamento.setId("665f1c2a9b1e8a3d4c5b6c0" + numero);
        lancamento.setParcelamento(new Parcelamento(GRUPO, numero, 5));
        return lancamento;
    }

    @Test
    void escopoFuturasRemoveDaParcelaIndicadaEmDiante() {
        var terceira = parcela(3);
        when(repositorio.buscar(USUARIO, terceira.getId())).thenReturn(Optional.of(terceira));
        when(repositorio.removerParcelas(USUARIO, GRUPO, 3)).thenReturn(3L);

        servico.excluir(USUARIO, terceira.getId(), EscopoDaExclusao.FUTURAS);

        verify(repositorio).removerParcelas(USUARIO, GRUPO, 3);
        verify(repositorio, never()).remover(anyString(), anyString());
    }

    @Test
    void escopoTodasRemoveOGrupoInteiroMesmoSemAPrimeira() {
        var segunda = parcela(2);
        when(repositorio.buscar(USUARIO, segunda.getId())).thenReturn(Optional.of(segunda));
        when(repositorio.removerParcelas(USUARIO, GRUPO, 0)).thenReturn(4L);

        servico.excluir(USUARIO, segunda.getId(), EscopoDaExclusao.TODAS);

        verify(repositorio).removerParcelas(USUARIO, GRUPO, 0);
    }

    @Test
    void escopoEstaEOPadraoRemoveSoAParcelaIndicada() {
        var segunda = parcela(2);
        when(repositorio.buscar(USUARIO, segunda.getId())).thenReturn(Optional.of(segunda));
        when(repositorio.remover(USUARIO, segunda.getId())).thenReturn(true);

        servico.excluir(USUARIO, segunda.getId(), EscopoDaExclusao.ESTA);
        servico.excluir(USUARIO, segunda.getId(), null);

        verify(repositorio, org.mockito.Mockito.times(2)).remover(USUARIO, segunda.getId());
        verify(repositorio, never()).removerParcelas(anyString(), anyString(), anyInt());
    }
}
