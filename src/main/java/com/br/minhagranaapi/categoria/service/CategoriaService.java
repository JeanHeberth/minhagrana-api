package com.br.minhagranaapi.categoria.service;

import com.br.minhagranaapi.categoria.domain.Categoria;
import com.br.minhagranaapi.categoria.domain.TipoCategoria;
import com.br.minhagranaapi.categoria.repository.CategoriaRepository;
import com.br.minhagranaapi.shared.erro.ConflitoException;
import com.br.minhagranaapi.shared.erro.OperacaoNaoPermitidaException;
import com.br.minhagranaapi.shared.erro.RecursoNaoEncontradoException;
import com.br.minhagranaapi.shared.persistencia.TransacoesMongo;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.bson.types.ObjectId;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

/**
 * Categorias padrão (globais, seção 5.4) e personalizadas do usuário (HU-09). Padrão só pode ser lida (RN08);
 * personalizada de outro usuário responde 404 (RN05). O nome é único por usuário e tipo, inclusive frente às
 * categorias padrão do mesmo tipo.
 */
@Service
public class CategoriaService {

    static final String ICONE_PADRAO = "category";
    static final String COR_PADRAO = "#9E9E9E";

    private final CategoriaRepository categorias;
    private final TransacoesMongo transacoes;
    private final Clock relogio;

    public CategoriaService(CategoriaRepository categorias, TransacoesMongo transacoes, Clock relogio) {
        this.categorias = categorias;
        this.transacoes = transacoes;
        this.relogio = relogio;
    }

    public List<Categoria> listar(String usuarioId, TipoCategoria tipo, boolean apenasAtivas) {
        return categorias.listarVisiveis(usuarioId, tipo, apenasAtivas);
    }

    public Categoria criar(String usuarioId, DadosDaCategoria dados) {
        var agora = agora();
        var categoria = new Categoria();
        categoria.setUsuarioId(usuarioId);
        aplicar(categoria, dados);
        categoria.setAtiva(true);
        categoria.setCriadoEm(agora);
        categoria.setAtualizadoEm(agora);
        exigirNomeLivreEntreAsPadrao(categoria);
        try {
            return categorias.inserir(categoria);
        } catch (DuplicateKeyException duplicada) {
            throw nomeRepetido();
        }
    }

    /** Categoria padrão ou do usuário; 404 se não existir ou for de outro (RN05). */
    public Categoria exigirVisivel(String usuarioId, String id) {
        if (!ObjectId.isValid(id)) {
            throw naoEncontrada();
        }
        return categorias.buscarVisivel(usuarioId, id).orElseThrow(CategoriaService::naoEncontrada);
    }

    /** Busca a categoria visível ao usuário: 404 se não existir ou for de outro (RN05), 403 se for padrão (RN08). */
    public Categoria exigirPersonalizada(String usuarioId, String id) {
        var categoria = exigirVisivel(usuarioId, id);
        if (categoria.isPadrao()) {
            throw new OperacaoNaoPermitidaException("Categorias padrão não podem ser alteradas.");
        }
        return categoria;
    }

    public Categoria editar(String usuarioId, String id, DadosDaCategoria dados) {
        var categoria = exigirPersonalizada(usuarioId, id);
        if (categoria.getTipo() != dados.tipo() && categorias.possuiLancamentos(usuarioId, id)) {
            throw new ConflitoException("A categoria tem lançamentos e não pode mudar de tipo.");
        }
        aplicar(categoria, dados);
        categoria.setAtualizadoEm(agora());
        exigirNomeLivreEntreAsPadrao(categoria);
        try {
            var editada = categorias.atualizar(categoria);
            if (editada == null) {
                throw naoEncontrada();
            }
            return editada;
        } catch (DuplicateKeyException duplicada) {
            throw nomeRepetido();
        }
    }

    /** Só exclui personalizada sem lançamentos; conferência e remoção na mesma transação. */
    public void excluir(String usuarioId, String id) {
        transacoes.executar(() -> {
            exigirPersonalizada(usuarioId, id);
            if (categorias.possuiLancamentos(usuarioId, id)) {
                throw new ConflitoException("A categoria tem lançamentos e só pode ser desativada.");
            }
            if (!categorias.remover(usuarioId, id)) {
                throw naoEncontrada();
            }
            return null;
        });
    }

    public void desativar(String usuarioId, String id) {
        alterarAtiva(usuarioId, id, false);
    }

    public void ativar(String usuarioId, String id) {
        alterarAtiva(usuarioId, id, true);
    }

    private void alterarAtiva(String usuarioId, String id, boolean ativa) {
        exigirPersonalizada(usuarioId, id);
        if (!categorias.alterarAtiva(usuarioId, id, ativa, agora())) {
            throw naoEncontrada();
        }
    }

    private void exigirNomeLivreEntreAsPadrao(Categoria categoria) {
        if (categorias.nomeDePadrao(categoria.getTipo(), categoria.getNome())) {
            throw nomeRepetido();
        }
    }

    private static void aplicar(Categoria categoria, DadosDaCategoria dados) {
        categoria.setNome(dados.nome().strip());
        categoria.setTipo(dados.tipo());
        categoria.setIcone(dados.icone() != null ? dados.icone() : valorOuPadrao(categoria.getIcone(), ICONE_PADRAO));
        categoria.setCor(dados.cor() != null ? dados.cor() : valorOuPadrao(categoria.getCor(), COR_PADRAO));
    }

    /** Campo ausente mantém o valor atual (PUT); sem valor atual (criação) assume o padrão de D3. */
    private static String valorOuPadrao(String atual, String padrao) {
        return atual != null ? atual : padrao;
    }

    private Instant agora() {
        return relogio.instant().truncatedTo(ChronoUnit.MILLIS);
    }

    private static RecursoNaoEncontradoException naoEncontrada() {
        return new RecursoNaoEncontradoException("Categoria não encontrada.");
    }

    private static ConflitoException nomeRepetido() {
        return new ConflitoException("Já existe uma categoria com este nome neste tipo.");
    }
}
