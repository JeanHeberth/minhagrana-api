package com.br.minhagranaapi.categoria.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.br.minhagranaapi.categoria.domain.Categoria;
import com.br.minhagranaapi.categoria.domain.TipoCategoria;
import com.br.minhagranaapi.categoria.repository.CategoriaRepository;
import com.br.minhagranaapi.shared.erro.ConflitoException;
import com.br.minhagranaapi.shared.erro.OperacaoNaoPermitidaException;
import com.br.minhagranaapi.shared.erro.RecursoNaoEncontradoException;
import com.br.minhagranaapi.shared.persistencia.TransacoesMongo;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;

/** Regras da HU-09 (MG-53): RN08 padrão protegida, RN05 isolamento, exclusão sem lançamentos e nome único por tipo. */
class CategoriaServiceTest {

    private static final Instant AGORA = Instant.parse("2026-12-08T17:00:00.987654Z");
    private static final Instant AGORA_MS = Instant.parse("2026-12-08T17:00:00.987Z");
    private static final String USUARIO = "665f1c2a9b1e8a3d4c5b6a01";
    private static final String CATEGORIA = "665f1c2a9b1e8a3d4c5b6a20";

    private final CategoriaRepository repositorio = mock(CategoriaRepository.class);
    private final TransacoesMongo transacoes = mock(TransacoesMongo.class);
    private final CategoriaService servico = new CategoriaService(repositorio, transacoes,
            Clock.fixed(AGORA, ZoneOffset.UTC));

    @BeforeEach
    @SuppressWarnings("unchecked")
    void transacaoExecutaAOperacao() {
        when(transacoes.executar(any())).thenAnswer(chamada -> ((Supplier<Object>) chamada.getArgument(0)).get());
    }

    private static Categoria categoria(String usuarioId, TipoCategoria tipo) {
        var categoria = new Categoria();
        categoria.setId(CATEGORIA);
        categoria.setUsuarioId(usuarioId);
        categoria.setNome("Pets");
        categoria.setTipo(tipo);
        categoria.setAtiva(true);
        categoria.setCriadoEm(Instant.parse("2026-01-01T00:00:00Z"));
        return categoria;
    }

    private void visivel(Categoria categoria) {
        when(repositorio.buscarVisivel(USUARIO, categoria.getId())).thenReturn(Optional.of(categoria));
    }

    private static DadosDaCategoria pets() {
        return new DadosDaCategoria("  Pets ", TipoCategoria.DESPESA, "pets", "#2E7D32");
    }

    @Test
    void listaPadraoEPersonalizadasRepassandoOsFiltros() {
        var lista = List.of(categoria(null, TipoCategoria.DESPESA), categoria(USUARIO, TipoCategoria.DESPESA));
        when(repositorio.listarVisiveis(USUARIO, TipoCategoria.DESPESA, true)).thenReturn(lista);

        assertThat(servico.listar(USUARIO, TipoCategoria.DESPESA, true)).isEqualTo(lista);
    }

    @Test
    void criaPersonalizadaAtivaDoUsuarioComNomeSemEspacosEDatas() {
        when(repositorio.inserir(any(Categoria.class))).thenAnswer(chamada -> {
            Categoria nova = chamada.getArgument(0);
            nova.setId(CATEGORIA);
            return nova;
        });

        var criada = servico.criar(USUARIO, pets());

        assertThat(criada.getId()).isEqualTo(CATEGORIA);
        assertThat(criada.getUsuarioId()).isEqualTo(USUARIO);
        assertThat(criada.isPadrao()).isFalse();
        assertThat(criada.getNome()).isEqualTo("Pets");
        assertThat(criada.getTipo()).isEqualTo(TipoCategoria.DESPESA);
        assertThat(criada.getIcone()).isEqualTo("pets");
        assertThat(criada.getCor()).isEqualTo("#2E7D32");
        assertThat(criada.isAtiva()).isTrue();
        assertThat(criada.getCriadoEm()).isEqualTo(AGORA_MS);
        assertThat(criada.getAtualizadoEm()).isEqualTo(AGORA_MS);
    }

    @Test
    void criaPersonalizadaSemIconeECorComOsValoresPadraoDeD3() {
        when(repositorio.inserir(any(Categoria.class))).thenAnswer(chamada -> chamada.getArgument(0));

        var criada = servico.criar(USUARIO, new DadosDaCategoria("Pets", TipoCategoria.DESPESA, null, null));

        assertThat(criada.getIcone()).isEqualTo("category");
        assertThat(criada.getCor()).isEqualTo("#9E9E9E");
    }

    @Test
    void edicaoSemIconeNemCorMantemOsValoresAtuais() {
        var existente = categoria(USUARIO, TipoCategoria.DESPESA);
        existente.setIcone("pets");
        existente.setCor("#2e7d32");
        visivel(existente);
        when(repositorio.atualizar(any(Categoria.class))).thenAnswer(chamada -> chamada.getArgument(0));

        var editada = servico.editar(USUARIO, CATEGORIA,
                new DadosDaCategoria("Pet shop", TipoCategoria.DESPESA, null, null));

        assertThat(editada.getIcone()).isEqualTo("pets");
        assertThat(editada.getCor()).isEqualTo("#2e7d32");
    }

    @Test
    void edicaoComIconeECorSubstituiOsValoresGravandoACorComoEnviada() {
        var existente = categoria(USUARIO, TipoCategoria.DESPESA);
        existente.setIcone("pets");
        existente.setCor("#2E7D32");
        visivel(existente);
        when(repositorio.atualizar(any(Categoria.class))).thenAnswer(chamada -> chamada.getArgument(0));

        var editada = servico.editar(USUARIO, CATEGORIA,
                new DadosDaCategoria("Pet shop", TipoCategoria.DESPESA, "home", "#abcdef"));

        assertThat(editada.getIcone()).isEqualTo("home");
        assertThat(editada.getCor()).isEqualTo("#abcdef");
    }

    @Test
    void nomeRepetidoNoMesmoTipoDa409() {
        when(repositorio.inserir(any(Categoria.class))).thenThrow(new DuplicateKeyException("E11000"));

        assertThatThrownBy(() -> servico.criar(USUARIO, pets()))
                .isInstanceOf(ConflitoException.class)
                .hasMessage("Já existe uma categoria com este nome neste tipo.");
    }

    @Test
    void nomeDeCategoriaPadraoDoMesmoTipoDa409() {
        when(repositorio.nomeDePadrao(TipoCategoria.DESPESA, "Mercado")).thenReturn(true);

        assertThatThrownBy(() -> servico.criar(USUARIO,
                new DadosDaCategoria(" Mercado ", TipoCategoria.DESPESA, null, null)))
                .isInstanceOf(ConflitoException.class)
                .hasMessage("Já existe uma categoria com este nome neste tipo.");
        verify(repositorio, never()).inserir(any());
    }

    @Test
    void categoriaPadraoNaoPodeSerEditadaExcluidaDesativadaNemAtivadaRn08() {
        visivel(categoria(null, TipoCategoria.DESPESA));

        assertThatThrownBy(() -> servico.editar(USUARIO, CATEGORIA, pets()))
                .isInstanceOf(OperacaoNaoPermitidaException.class)
                .hasMessage("Categorias padrão não podem ser alteradas.");
        assertThatThrownBy(() -> servico.excluir(USUARIO, CATEGORIA)).isInstanceOf(OperacaoNaoPermitidaException.class);
        assertThatThrownBy(() -> servico.desativar(USUARIO, CATEGORIA)).isInstanceOf(OperacaoNaoPermitidaException.class);
        assertThatThrownBy(() -> servico.ativar(USUARIO, CATEGORIA)).isInstanceOf(OperacaoNaoPermitidaException.class);
        verify(repositorio, never()).atualizar(any());
        verify(repositorio, never()).remover(anyString(), anyString());
        verify(repositorio, never()).alterarAtiva(anyString(), anyString(), anyBoolean(), any());
    }

    @Test
    void categoriaDeOutroUsuarioOuIdInvalidoDa404() {
        when(repositorio.buscarVisivel(anyString(), anyString())).thenReturn(Optional.empty());

        for (var id : List.of(CATEGORIA, "nao-e-objectid")) {
            assertThatThrownBy(() -> servico.exigirPersonalizada(USUARIO, id))
                    .isInstanceOf(RecursoNaoEncontradoException.class)
                    .hasMessage("Categoria não encontrada.");
            assertThatThrownBy(() -> servico.editar(USUARIO, id, pets())).isInstanceOf(RecursoNaoEncontradoException.class);
            assertThatThrownBy(() -> servico.excluir(USUARIO, id)).isInstanceOf(RecursoNaoEncontradoException.class);
            assertThatThrownBy(() -> servico.desativar(USUARIO, id)).isInstanceOf(RecursoNaoEncontradoException.class);
            assertThatThrownBy(() -> servico.ativar(USUARIO, id)).isInstanceOf(RecursoNaoEncontradoException.class);
        }
        verify(repositorio, never()).buscarVisivel(USUARIO, "nao-e-objectid");
    }

    @Test
    void editaPersonalizadaMantendoDonoCriacaoEStatus() {
        var existente = categoria(USUARIO, TipoCategoria.DESPESA);
        existente.setAtiva(false);
        visivel(existente);
        when(repositorio.atualizar(any(Categoria.class))).thenAnswer(chamada -> chamada.getArgument(0));

        var editada = servico.editar(USUARIO, CATEGORIA,
                new DadosDaCategoria(" Pet shop ", TipoCategoria.DESPESA, null, "#000000"));

        assertThat(editada.getNome()).isEqualTo("Pet shop");
        assertThat(editada.getCor()).isEqualTo("#000000");
        assertThat(editada.isAtiva()).isFalse();
        assertThat(editada.getUsuarioId()).isEqualTo(USUARIO);
        assertThat(editada.getCriadoEm()).isEqualTo(Instant.parse("2026-01-01T00:00:00Z"));
        assertThat(editada.getAtualizadoEm()).isEqualTo(AGORA_MS);
    }

    @Test
    void edicaoComNomeRepetidoOuDePadraoDa409() {
        visivel(categoria(USUARIO, TipoCategoria.DESPESA));
        when(repositorio.atualizar(any(Categoria.class))).thenThrow(new DuplicateKeyException("E11000"));
        assertThatThrownBy(() -> servico.editar(USUARIO, CATEGORIA, pets())).isInstanceOf(ConflitoException.class);

        when(repositorio.nomeDePadrao(TipoCategoria.RECEITA, "Salário")).thenReturn(true);
        when(repositorio.possuiLancamentos(USUARIO, CATEGORIA)).thenReturn(false);
        assertThatThrownBy(() -> servico.editar(USUARIO, CATEGORIA,
                new DadosDaCategoria("Salário", TipoCategoria.RECEITA, null, null)))
                .isInstanceOf(ConflitoException.class)
                .hasMessage("Já existe uma categoria com este nome neste tipo.");
    }

    @Test
    void trocarOTipoDeCategoriaComLancamentosDa409() {
        visivel(categoria(USUARIO, TipoCategoria.DESPESA));
        when(repositorio.possuiLancamentos(USUARIO, CATEGORIA)).thenReturn(true);

        assertThatThrownBy(() -> servico.editar(USUARIO, CATEGORIA,
                new DadosDaCategoria("Pets", TipoCategoria.RECEITA, null, null)))
                .isInstanceOf(ConflitoException.class)
                .hasMessage("A categoria tem lançamentos e não pode mudar de tipo.");
        verify(repositorio, never()).atualizar(any());
    }

    @Test
    void edicaoQueNaoEncontraMaisACategoriaDa404() {
        visivel(categoria(USUARIO, TipoCategoria.DESPESA));
        when(repositorio.atualizar(any(Categoria.class))).thenReturn(null);

        assertThatThrownBy(() -> servico.editar(USUARIO, CATEGORIA, pets()))
                .isInstanceOf(RecursoNaoEncontradoException.class);
    }

    @Test
    void excluiPersonalizadaSemLancamentosNumaTransacao() {
        visivel(categoria(USUARIO, TipoCategoria.DESPESA));
        when(repositorio.possuiLancamentos(USUARIO, CATEGORIA)).thenReturn(false);
        when(repositorio.remover(USUARIO, CATEGORIA)).thenReturn(true);

        servico.excluir(USUARIO, CATEGORIA);

        verify(transacoes).executar(any());
        verify(repositorio).remover(USUARIO, CATEGORIA);
    }

    @Test
    void personalizadaComLancamentosNaoPodeSerExcluida() {
        visivel(categoria(USUARIO, TipoCategoria.DESPESA));
        when(repositorio.possuiLancamentos(USUARIO, CATEGORIA)).thenReturn(true);

        assertThatThrownBy(() -> servico.excluir(USUARIO, CATEGORIA))
                .isInstanceOf(ConflitoException.class)
                .hasMessage("A categoria tem lançamentos e só pode ser desativada.");
        verify(repositorio, never()).remover(anyString(), anyString());
    }

    @Test
    void desativaEAtivaPersonalizada() {
        visivel(categoria(USUARIO, TipoCategoria.RECEITA));
        when(repositorio.alterarAtiva(USUARIO, CATEGORIA, false, AGORA_MS)).thenReturn(true);
        when(repositorio.alterarAtiva(USUARIO, CATEGORIA, true, AGORA_MS)).thenReturn(true);

        servico.desativar(USUARIO, CATEGORIA);
        servico.ativar(USUARIO, CATEGORIA);

        verify(repositorio).alterarAtiva(USUARIO, CATEGORIA, false, AGORA_MS);
        verify(repositorio).alterarAtiva(USUARIO, CATEGORIA, true, AGORA_MS);
    }

    @Test
    void desativarQueNaoEncontraMaisACategoriaDa404() {
        visivel(categoria(USUARIO, TipoCategoria.RECEITA));
        when(repositorio.alterarAtiva(anyString(), anyString(), anyBoolean(), any())).thenReturn(false);

        assertThatThrownBy(() -> servico.desativar(USUARIO, CATEGORIA)).isInstanceOf(RecursoNaoEncontradoException.class);
    }

    @Test
    void exigirVisivelDevolvePadraoOuPersonalizadaE404ParaOutroUsuarioOuIdInvalido() {
        var padrao = categoria(null, TipoCategoria.DESPESA);
        visivel(padrao);
        assertThat(servico.exigirVisivel(USUARIO, CATEGORIA)).isSameAs(padrao);

        when(repositorio.buscarVisivel(USUARIO, "665f1c2a9b1e8a3d4c5b6a99")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> servico.exigirVisivel(USUARIO, "665f1c2a9b1e8a3d4c5b6a99"))
                .isInstanceOf(RecursoNaoEncontradoException.class).hasMessage("Categoria não encontrada.");
        assertThatThrownBy(() -> servico.exigirVisivel(USUARIO, "x")).isInstanceOf(RecursoNaoEncontradoException.class);
    }
}
