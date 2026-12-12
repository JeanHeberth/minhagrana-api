package com.br.minhagranaapi.orcamento.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.br.minhagranaapi.categoria.domain.Categoria;
import com.br.minhagranaapi.categoria.domain.TipoCategoria;
import com.br.minhagranaapi.categoria.service.CategoriaService;
import com.br.minhagranaapi.orcamento.domain.Orcamento;
import com.br.minhagranaapi.orcamento.domain.AlertaOrcamento;
import com.br.minhagranaapi.orcamento.domain.StatusOrcamento;
import com.br.minhagranaapi.orcamento.repository.OrcamentoRepository;
import com.br.minhagranaapi.shared.erro.CamposInvalidosException;
import com.br.minhagranaapi.shared.erro.ConflitoException;
import com.br.minhagranaapi.shared.erro.RecursoNaoEncontradoException;
import com.br.minhagranaapi.shared.erro.RegraDeNegocioException;
import com.br.minhagranaapi.shared.persistencia.TransacoesMongo;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DuplicateKeyException;

/** HU-15 e HU-16 (MG-77): RN05 isolamento, RN12 orçamento único por categoria e mês, RN13 status. */
class OrcamentoServiceTest {

    private static final Instant AGORA = Instant.parse("2026-12-08T15:00:00.123456Z");
    private static final Instant AGORA_MS = Instant.parse("2026-12-08T15:00:00.123Z");
    private static final String USUARIO = "665f1c2a9b1e8a3d4c5b6a01";
    private static final String MERCADO = "665f1c2a9b1e8a3d4c5b6a20";
    private static final String LAZER = "665f1c2a9b1e8a3d4c5b6a21";
    private static final String SALARIO = "665f1c2a9b1e8a3d4c5b6a22";
    private static final String ORCAMENTO = "665f1c2a9b1e8a3d4c5b6a30";
    private static final String JANEIRO = "2027-01";
    private static final String FEVEREIRO = "2027-02";

    private final OrcamentoRepository repositorio = mock(OrcamentoRepository.class);
    private final CategoriaService categorias = mock(CategoriaService.class);
    private final TransacoesMongo transacoes = mock(TransacoesMongo.class);
    private final OrcamentoService servico = new OrcamentoService(repositorio, categorias, transacoes,
            Clock.fixed(AGORA, ZoneOffset.UTC));

    @BeforeEach
    @SuppressWarnings("unchecked")
    void transacaoExecutaAOperacao() {
        when(transacoes.executar(any())).thenAnswer(chamada -> ((Supplier<Object>) chamada.getArgument(0)).get());
        when(repositorio.gastoPorCategoria(any(), any(), anyCollection())).thenReturn(Map.of());
    }

    private static Categoria categoria(String id, String nome, TipoCategoria tipo, boolean ativa) {
        var categoria = new Categoria();
        categoria.setId(id);
        categoria.setNome(nome);
        categoria.setTipo(tipo);
        categoria.setAtiva(ativa);
        return categoria;
    }

    private static Orcamento orcamento(String id, String categoriaId, String mes, String limite) {
        var orcamento = new Orcamento();
        orcamento.setId(id);
        orcamento.setUsuarioId(USUARIO);
        orcamento.setCategoriaId(categoriaId);
        orcamento.setMes(mes);
        orcamento.setValorLimite(new BigDecimal(limite));
        return orcamento;
    }

    private void despesasVisiveis(Categoria... lista) {
        when(categorias.listar(eq(USUARIO), eq(TipoCategoria.DESPESA), eq(false))).thenReturn(List.of(lista));
    }

    private void despesasAtivas(Categoria... lista) {
        when(categorias.listar(eq(USUARIO), eq(TipoCategoria.DESPESA), eq(true))).thenReturn(List.of(lista));
    }

    @Test
    void statusMudaEmOitentaECemPorCento() {
        despesasVisiveis(categoria(MERCADO, "Mercado", TipoCategoria.DESPESA, true));
        when(repositorio.listarDoMes(USUARIO, JANEIRO))
                .thenReturn(List.of(orcamento(ORCAMENTO, MERCADO, JANEIRO, "200.00")));

        var casos = Map.of("0", StatusOrcamento.OK, "159.98", StatusOrcamento.OK, "160", StatusOrcamento.ATENCAO,
                "199.98", StatusOrcamento.ATENCAO, "200", StatusOrcamento.ESTOURADO, "301", StatusOrcamento.ESTOURADO);
        casos.forEach((gasto, esperado) -> {
            when(repositorio.gastoPorCategoria(eq(USUARIO), eq(JANEIRO), anyCollection()))
                    .thenReturn(Map.of(MERCADO, new BigDecimal(gasto)));
            assertThat(servico.listar(USUARIO, JANEIRO).get(0).status()).as(gasto).isEqualTo(esperado);
        });
    }

    @Test
    void percentualTemDuasCasasEGastoSemLancamentosEZero() {
        despesasVisiveis(categoria(MERCADO, "Mercado", TipoCategoria.DESPESA, true),
                categoria(LAZER, "Lazer", TipoCategoria.DESPESA, true));
        when(repositorio.listarDoMes(USUARIO, JANEIRO)).thenReturn(List.of(
                orcamento(ORCAMENTO, MERCADO, JANEIRO, "1350.00"),
                orcamento("665f1c2a9b1e8a3d4c5b6a31", LAZER, JANEIRO, "300.00")));
        when(repositorio.gastoPorCategoria(eq(USUARIO), eq(JANEIRO), anyCollection()))
                .thenReturn(Map.of(MERCADO, new BigDecimal("1142.37")));

        var lista = servico.listar(USUARIO, JANEIRO);

        assertThat(lista.get(0).percentual().toPlainString()).isEqualTo("84.62");
        assertThat(lista.get(0).status()).isEqualTo(StatusOrcamento.ATENCAO);
        assertThat(lista.get(1).gasto().toPlainString()).isEqualTo("0.00");
        assertThat(lista.get(1).percentual().toPlainString()).isEqualTo("0.00");
        assertThat(lista.get(1).status()).isEqualTo(StatusOrcamento.OK);
    }

    @Test
    void listaSemMesUsaOMesAtualDeSaoPaulo() {
        var viradaUtc = new OrcamentoService(repositorio, categorias, transacoes,
                Clock.fixed(Instant.parse("2026-12-01T01:00:00Z"), ZoneOffset.UTC));
        despesasVisiveis();
        when(repositorio.listarDoMes(USUARIO, "2026-11")).thenReturn(List.of());

        assertThat(viradaUtc.listar(USUARIO, null)).isEmpty();

        verify(repositorio).listarDoMes(USUARIO, "2026-11");
    }

    @Test
    void listaIgnoraOrcamentoDeCategoriaQueNaoExisteMais() {
        despesasVisiveis(categoria(MERCADO, "Mercado", TipoCategoria.DESPESA, true));
        when(repositorio.listarDoMes(USUARIO, JANEIRO)).thenReturn(List.of(
                orcamento(ORCAMENTO, MERCADO, JANEIRO, "100.00"),
                orcamento("665f1c2a9b1e8a3d4c5b6a31", LAZER, JANEIRO, "100.00")));

        var lista = servico.listar(USUARIO, JANEIRO);

        assertThat(lista).hasSize(1);
        assertThat(lista.get(0).orcamento().getId()).isEqualTo(ORCAMENTO);
    }

    @Test
    void criaOrcamentoComDonoMesELimiteComDuasCasas() {
        when(categorias.exigirVisivel(USUARIO, MERCADO))
                .thenReturn(categoria(MERCADO, "Mercado", TipoCategoria.DESPESA, true));
        when(repositorio.inserir(any(Orcamento.class))).thenAnswer(chamada -> {
            Orcamento novo = chamada.getArgument(0);
            novo.setId(ORCAMENTO);
            return novo;
        });

        var criado = servico.criar(USUARIO, MERCADO, JANEIRO, new BigDecimal("1350"));

        var gravado = ArgumentCaptor.forClass(Orcamento.class);
        verify(repositorio).inserir(gravado.capture());
        assertThat(gravado.getValue().getUsuarioId()).isEqualTo(USUARIO);
        assertThat(gravado.getValue().getCategoriaId()).isEqualTo(MERCADO);
        assertThat(gravado.getValue().getMes()).isEqualTo(JANEIRO);
        assertThat(gravado.getValue().getValorLimite().toPlainString()).isEqualTo("1350.00");
        assertThat(gravado.getValue().getCriadoEm()).isEqualTo(AGORA_MS);
        assertThat(gravado.getValue().getAtualizadoEm()).isEqualTo(AGORA_MS);
        assertThat(criado.orcamento().getId()).isEqualTo(ORCAMENTO);
        assertThat(criado.categoria().nome()).isEqualTo("Mercado");
        assertThat(criado.status()).isEqualTo(StatusOrcamento.OK);
    }

    @Test
    void categoriaDeReceitaResponde422SemGravar() {
        when(categorias.exigirVisivel(USUARIO, SALARIO))
                .thenReturn(categoria(SALARIO, "Salário", TipoCategoria.RECEITA, true));

        assertThatThrownBy(() -> servico.criar(USUARIO, SALARIO, JANEIRO, new BigDecimal("100")))
                .isInstanceOf(RegraDeNegocioException.class);

        verify(repositorio, never()).inserir(any());
    }

    @Test
    void categoriaDeOutroUsuarioOuInexistenteResponde404() {
        when(categorias.exigirVisivel(USUARIO, MERCADO)).thenThrow(new RecursoNaoEncontradoException("Categoria não encontrada."));

        assertThatThrownBy(() -> servico.criar(USUARIO, MERCADO, JANEIRO, new BigDecimal("100")))
                .isInstanceOf(RecursoNaoEncontradoException.class);

        verify(repositorio, never()).inserir(any());
    }

    @Test
    void segundoOrcamentoDaMesmaCategoriaNoMesResponde409() {
        when(categorias.exigirVisivel(USUARIO, MERCADO))
                .thenReturn(categoria(MERCADO, "Mercado", TipoCategoria.DESPESA, true));
        when(repositorio.inserir(any(Orcamento.class))).thenThrow(new DuplicateKeyException("duplicado"));

        assertThatThrownBy(() -> servico.criar(USUARIO, MERCADO, JANEIRO, new BigDecimal("100")))
                .isInstanceOf(ConflitoException.class);
    }

    @Test
    void copiarDeMesSemOrcamentosDevolveListaVazia() {
        when(repositorio.listarDoMes(USUARIO, JANEIRO)).thenReturn(List.of());

        assertThat(servico.copiar(USUARIO, JANEIRO, FEVEREIRO)).isEmpty();

        verify(repositorio, never()).inserirTodos(anyList());
    }

    @Test
    void copiarComMesesIguaisResponde400() {
        assertThatThrownBy(() -> servico.copiar(USUARIO, JANEIRO, JANEIRO))
                .isInstanceOfSatisfying(CamposInvalidosException.class, erro ->
                        assertThat(erro.erros()).extracting("campo").containsExactly("para"));

        verify(repositorio, never()).inserirTodos(anyList());
    }

    @Test
    void copiarSoCategoriasAtivasEMantemOQueJaTemOrcamentoNoDestino() {
        var desativada = "665f1c2a9b1e8a3d4c5b6a23";
        var excluida = "665f1c2a9b1e8a3d4c5b6a24";
        var comOrcamento = "665f1c2a9b1e8a3d4c5b6a25";
        despesasAtivas(categoria(MERCADO, "Mercado", TipoCategoria.DESPESA, true),
                categoria(comOrcamento, "Transporte", TipoCategoria.DESPESA, true));
        when(repositorio.listarDoMes(USUARIO, JANEIRO)).thenReturn(List.of(
                orcamento("665f1c2a9b1e8a3d4c5b6a31", MERCADO, JANEIRO, "1350.00"),
                orcamento("665f1c2a9b1e8a3d4c5b6a32", desativada, JANEIRO, "100.00"),
                orcamento("665f1c2a9b1e8a3d4c5b6a33", excluida, JANEIRO, "100.00"),
                orcamento("665f1c2a9b1e8a3d4c5b6a34", comOrcamento, JANEIRO, "500.00")));
        when(repositorio.listarDoMes(USUARIO, FEVEREIRO))
                .thenReturn(List.of(orcamento("665f1c2a9b1e8a3d4c5b6a35", comOrcamento, FEVEREIRO, "700.00")));
        when(repositorio.inserirTodos(anyList())).thenAnswer(chamada -> {
            List<Orcamento> novos = chamada.getArgument(0);
            novos.forEach(novo -> novo.setId(ORCAMENTO));
            return novos;
        });

        var copiados = servico.copiar(USUARIO, JANEIRO, FEVEREIRO);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Orcamento>> gravados = ArgumentCaptor.forClass(List.class);
        verify(repositorio).inserirTodos(gravados.capture());
        assertThat(gravados.getValue()).hasSize(1);
        var novo = gravados.getValue().get(0);
        assertThat(novo.getUsuarioId()).isEqualTo(USUARIO);
        assertThat(novo.getCategoriaId()).isEqualTo(MERCADO);
        assertThat(novo.getMes()).isEqualTo(FEVEREIRO);
        assertThat(novo.getValorLimite().toPlainString()).isEqualTo("1350.00");
        assertThat(novo.getCriadoEm()).isEqualTo(AGORA_MS);
        assertThat(copiados).hasSize(1);
        assertThat(copiados.get(0).categoria().nome()).isEqualTo("Mercado");
        assertThat(copiados.get(0).orcamento().getMes()).isEqualTo(FEVEREIRO);
    }

    @Test
    void editaSoOLimiteComDuasCasasEDevolveComGasto() {
        when(repositorio.buscar(USUARIO, ORCAMENTO))
                .thenReturn(Optional.of(orcamento(ORCAMENTO, MERCADO, JANEIRO, "1350.00")));
        when(repositorio.atualizarLimite(eq(USUARIO), eq(ORCAMENTO), any(), any()))
                .thenReturn(orcamento(ORCAMENTO, MERCADO, JANEIRO, "1500.00"));
        despesasVisiveis(categoria(MERCADO, "Mercado", TipoCategoria.DESPESA, true));
        when(repositorio.gastoPorCategoria(eq(USUARIO), eq(JANEIRO), anyCollection()))
                .thenReturn(Map.of(MERCADO, new BigDecimal("1500")));

        var editado = servico.editar(USUARIO, ORCAMENTO, new BigDecimal("1500"));

        var limite = ArgumentCaptor.forClass(BigDecimal.class);
        verify(repositorio).atualizarLimite(eq(USUARIO), eq(ORCAMENTO), limite.capture(), eq(AGORA_MS));
        assertThat(limite.getValue().toPlainString()).isEqualTo("1500.00");
        assertThat(editado.orcamento().getValorLimite()).isEqualByComparingTo("1500.00");
        assertThat(editado.status()).isEqualTo(StatusOrcamento.ESTOURADO);
    }

    @Test
    void editarEExcluirOrcamentoInexistenteOuDeOutroUsuarioResponde404() {
        when(repositorio.buscar(USUARIO, ORCAMENTO)).thenReturn(Optional.empty());
        when(repositorio.remover(USUARIO, ORCAMENTO)).thenReturn(false);

        assertThatThrownBy(() -> servico.editar(USUARIO, ORCAMENTO, BigDecimal.ONE))
                .isInstanceOf(RecursoNaoEncontradoException.class);
        assertThatThrownBy(() -> servico.excluir(USUARIO, ORCAMENTO))
                .isInstanceOf(RecursoNaoEncontradoException.class);
        assertThatThrownBy(() -> servico.exigir(USUARIO, "nao-e-id"))
                .isInstanceOf(RecursoNaoEncontradoException.class);
        verify(repositorio, never()).atualizarLimite(any(), any(), any(), any());
    }

    @Test
    void excluiOrcamentoDoUsuario() {
        when(repositorio.remover(USUARIO, ORCAMENTO)).thenReturn(true);

        servico.excluir(USUARIO, ORCAMENTO);

        verify(repositorio).remover(USUARIO, ORCAMENTO);
    }

    private void orcamentoDeMercado(String limite, String gasto) {
        when(repositorio.buscarDaCategoria(USUARIO, MERCADO, JANEIRO))
                .thenReturn(Optional.of(orcamento(ORCAMENTO, MERCADO, JANEIRO, limite)));
        when(repositorio.gastoPorCategoria(eq(USUARIO), eq(JANEIRO), anyCollection()))
                .thenReturn(Map.of(MERCADO, new BigDecimal(gasto)));
    }

    private static final LocalDate DIA_DE_JANEIRO = LocalDate.of(2027, 1, 10);

    @Test
    void statusDoMesEVazioSemOrcamentoParaACategoriaEOMes() {
        when(repositorio.buscarDaCategoria(USUARIO, MERCADO, JANEIRO)).thenReturn(Optional.empty());

        assertThat(servico.statusDoMes(USUARIO, MERCADO, DIA_DE_JANEIRO)).isEmpty();
        assertThat(servico.statusDoMes(USUARIO, "invalido", DIA_DE_JANEIRO)).isEmpty();
        assertThat(servico.statusDoMes(USUARIO, null, DIA_DE_JANEIRO)).isEmpty();
    }

    @Test
    void statusDoMesSegueARn13ComPagoEPendente() {
        orcamentoDeMercado("100.00", "80.00");

        assertThat(servico.statusDoMes(USUARIO, MERCADO, DIA_DE_JANEIRO)).contains(StatusOrcamento.ATENCAO);
    }

    @Test
    void alertaQuandoOStatusMudaParaAtencaoOuEstourado() {
        orcamentoDeMercado("100.00", "84.60");
        despesaVisivel();

        var alerta = servico.alertaApos(USUARIO, MERCADO, DIA_DE_JANEIRO, Optional.of(StatusOrcamento.OK));

        assertThat(alerta).contains(new AlertaOrcamento("Mercado", new BigDecimal("84.60"),
                StatusOrcamento.ATENCAO));
    }

    @Test
    void alertaDeEstouroQuandoPassaDeAtencao() {
        orcamentoDeMercado("100.00", "100.00");
        despesaVisivel();

        assertThat(servico.alertaApos(USUARIO, MERCADO, DIA_DE_JANEIRO, Optional.of(StatusOrcamento.ATENCAO))
                .map(AlertaOrcamento::status)).contains(StatusOrcamento.ESTOURADO);
    }

    @Test
    void semAlertaQuandoOStatusNaoMuda() {
        orcamentoDeMercado("100.00", "90.00");
        despesaVisivel();

        assertThat(servico.alertaApos(USUARIO, MERCADO, DIA_DE_JANEIRO, Optional.of(StatusOrcamento.ATENCAO)))
                .isEmpty();
    }

    @Test
    void semAlertaQuandoOStatusFinalEOk() {
        orcamentoDeMercado("100.00", "50.00");
        despesaVisivel();

        assertThat(servico.alertaApos(USUARIO, MERCADO, DIA_DE_JANEIRO, Optional.of(StatusOrcamento.ATENCAO)))
                .isEmpty();
    }

    @Test
    void semAlertaQuandoNaoHaOrcamentoAntesOuDepois() {
        when(repositorio.buscarDaCategoria(USUARIO, MERCADO, JANEIRO)).thenReturn(Optional.empty());

        assertThat(servico.alertaApos(USUARIO, MERCADO, DIA_DE_JANEIRO, Optional.empty())).isEmpty();
        assertThat(servico.alertaApos(USUARIO, MERCADO, DIA_DE_JANEIRO, Optional.of(StatusOrcamento.OK))).isEmpty();
    }

    @Test
    void reducaoParaAtencaoGeraAlerta() {
        orcamentoDeMercado("100.00", "85.00");
        despesaVisivel();

        assertThat(servico.alertaApos(USUARIO, MERCADO, DIA_DE_JANEIRO, Optional.of(StatusOrcamento.ESTOURADO))
                .map(AlertaOrcamento::status)).contains(StatusOrcamento.ATENCAO);
    }

    private void despesaVisivel() {
        when(categorias.exigirVisivel(USUARIO, MERCADO))
                .thenReturn(categoria(MERCADO, "Mercado", TipoCategoria.DESPESA, true));
    }
}
