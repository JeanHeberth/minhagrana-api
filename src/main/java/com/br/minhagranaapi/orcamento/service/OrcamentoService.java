package com.br.minhagranaapi.orcamento.service;

import com.br.minhagranaapi.categoria.domain.Categoria;
import com.br.minhagranaapi.categoria.domain.TipoCategoria;
import com.br.minhagranaapi.categoria.service.CategoriaService;
import com.br.minhagranaapi.lancamento.domain.Referencia;
import com.br.minhagranaapi.orcamento.domain.AlertaOrcamento;
import com.br.minhagranaapi.orcamento.domain.Orcamento;
import com.br.minhagranaapi.orcamento.domain.StatusOrcamento;
import com.br.minhagranaapi.orcamento.domain.OrcamentoComGasto;
import com.br.minhagranaapi.orcamento.repository.OrcamentoRepository;
import com.br.minhagranaapi.shared.erro.CamposInvalidosException;
import com.br.minhagranaapi.shared.erro.CamposInvalidosException.CampoInvalido;
import com.br.minhagranaapi.shared.erro.ConflitoException;
import com.br.minhagranaapi.shared.erro.RecursoNaoEncontradoException;
import com.br.minhagranaapi.shared.erro.RegraDeNegocioException;
import com.br.minhagranaapi.shared.persistencia.TransacoesMongo;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.bson.types.ObjectId;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

/**
 * Orçamentos mensais por categoria de despesa (HU-15, HU-16). Toda operação filtra pelo dono e orçamento de outro
 * usuário responde 404 (RN05). Só categoria de despesa tem orçamento, um por categoria e mês (RN12). O gasto é a
 * soma das despesas, pagas ou pendentes, da categoria no mês, e o status segue a RN13.
 */
@Service
public class OrcamentoService {

    private static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");

    private final OrcamentoRepository orcamentos;
    private final CategoriaService categorias;
    private final TransacoesMongo transacoes;
    private final Clock relogio;

    public OrcamentoService(OrcamentoRepository orcamentos, CategoriaService categorias, TransacoesMongo transacoes,
            Clock relogio) {
        this.orcamentos = orcamentos;
        this.categorias = categorias;
        this.transacoes = transacoes;
        this.relogio = relogio;
    }

    /** Orçamentos do mês (padrão: o atual em America/Sao_Paulo). Os de categoria que não existe mais ficam de fora. */
    public List<OrcamentoComGasto> listar(String usuarioId, String mes) {
        var alvo = mes != null ? mes : YearMonth.now(relogio.withZone(FUSO)).toString();
        var referencias = referencias(categorias.listar(usuarioId, TipoCategoria.DESPESA, false));
        var doMes = orcamentos.listarDoMes(usuarioId, alvo).stream()
                .filter(orcamento -> referencias.containsKey(orcamento.getCategoriaId())).toList();
        return comGasto(usuarioId, alvo, doMes, referencias);
    }

    public OrcamentoComGasto criar(String usuarioId, String categoriaId, String mes, BigDecimal valorLimite) {
        var categoria = categorias.exigirVisivel(usuarioId, categoriaId);
        if (categoria.getTipo() != TipoCategoria.DESPESA) {
            throw new RegraDeNegocioException("Só categorias de despesa têm orçamento.");
        }
        var orcamento = novo(usuarioId, categoria.getId(), mes, valorLimite, agora());
        try {
            var criado = orcamentos.inserir(orcamento);
            return comGasto(usuarioId, mes, List.of(criado), Map.of(categoria.getId(), referencia(categoria))).get(0);
        } catch (DuplicateKeyException duplicado) {
            throw jaExiste();
        }
    }

    /**
     * Copia os orçamentos de {@code de} para {@code para}, só de categorias de despesa ativas. Categorias que já têm
     * orçamento no destino são mantidas. Origem sem orçamentos devolve lista vazia.
     */
    public List<OrcamentoComGasto> copiar(String usuarioId, String de, String para) {
        if (de.equals(para)) {
            throw new CamposInvalidosException(List.of(new CampoInvalido("para", "deve ser diferente de de")));
        }
        return transacoes.executar(() -> {
            var origem = orcamentos.listarDoMes(usuarioId, de);
            if (origem.isEmpty()) {
                return List.of();
            }
            var ativas = referencias(categorias.listar(usuarioId, TipoCategoria.DESPESA, true));
            Set<String> jaComOrcamento = orcamentos.listarDoMes(usuarioId, para).stream()
                    .map(Orcamento::getCategoriaId).collect(Collectors.toSet());
            var agora = agora();
            var novos = origem.stream()
                    .filter(orcamento -> ativas.containsKey(orcamento.getCategoriaId()))
                    .filter(orcamento -> !jaComOrcamento.contains(orcamento.getCategoriaId()))
                    .map(orcamento -> novo(usuarioId, orcamento.getCategoriaId(), para, orcamento.getValorLimite(),
                            agora))
                    .toList();
            if (novos.isEmpty()) {
                return List.of();
            }
            try {
                return comGasto(usuarioId, para, orcamentos.inserirTodos(novos), ativas);
            } catch (DuplicateKeyException duplicado) {
                throw jaExiste();
            }
        });
    }

    /** Orçamento do usuário; 404 se não existir ou for de outro (RN05). */
    public Orcamento exigir(String usuarioId, String id) {
        if (!ObjectId.isValid(id)) {
            throw naoEncontrado();
        }
        return orcamentos.buscar(usuarioId, id).orElseThrow(OrcamentoService::naoEncontrado);
    }

    /** Altera só o limite; mês e categoria não mudam. */
    public OrcamentoComGasto editar(String usuarioId, String id, BigDecimal valorLimite) {
        var atual = exigir(usuarioId, id);
        var editado = orcamentos.atualizarLimite(usuarioId, id, duasCasas(valorLimite), agora());
        if (editado == null) {
            throw naoEncontrado();
        }
        var referencias = referencias(categorias.listar(usuarioId, TipoCategoria.DESPESA, false));
        return comGasto(usuarioId, atual.getMes(), List.of(editado), referencias).get(0);
    }

    /** Status do orçamento da categoria no mês da data, ou vazio se não houver orçamento (HU-16). */
    public Optional<StatusOrcamento> statusDoMes(String usuarioId, String categoriaId, LocalDate data) {
        return acompanhar(usuarioId, categoriaId, data).map(OrcamentoComGasto::status);
    }

    /**
     * Alerta de um lançamento já gravado: só quando o status do orçamento mudou em relação ao de antes da operação e
     * o novo é ATENCAO ou ESTOURADO. Sem orçamento antes ou depois, ou sem mudança, não há alerta.
     */
    public Optional<AlertaOrcamento> alertaApos(String usuarioId, String categoriaId, LocalDate data,
            Optional<StatusOrcamento> antes) {
        if (antes.isEmpty()) {
            return Optional.empty();
        }
        return acompanhar(usuarioId, categoriaId, data)
                .filter(atual -> atual.status() != StatusOrcamento.OK && atual.status() != antes.get())
                .map(atual -> new AlertaOrcamento(categorias.exigirVisivel(usuarioId, categoriaId).getNome(),
                        atual.percentual(), atual.status()));
    }

    private Optional<OrcamentoComGasto> acompanhar(String usuarioId, String categoriaId, LocalDate data) {
        if (categoriaId == null || data == null) {
            return Optional.empty();
        }
        var mes = YearMonth.from(data).toString();
        return orcamentos.buscarDaCategoria(usuarioId, categoriaId, mes).map(orcamento -> {
            var gasto = orcamentos.gastoPorCategoria(usuarioId, mes, List.of(categoriaId))
                    .getOrDefault(categoriaId, BigDecimal.ZERO);
            return OrcamentoComGasto.de(orcamento, new Referencia(categoriaId, null), gasto);
        });
    }

    public void excluir(String usuarioId, String id) {
        if (!ObjectId.isValid(id) || !orcamentos.remover(usuarioId, id)) {
            throw naoEncontrado();
        }
    }

    private List<OrcamentoComGasto> comGasto(String usuarioId, String mes, List<Orcamento> lista,
            Map<String, Referencia> referencias) {
        if (lista.isEmpty()) {
            return List.of();
        }
        var gastos = orcamentos.gastoPorCategoria(usuarioId, mes,
                lista.stream().map(Orcamento::getCategoriaId).distinct().toList());
        return lista.stream().map(orcamento -> OrcamentoComGasto.de(orcamento,
                referencias.get(orcamento.getCategoriaId()),
                gastos.getOrDefault(orcamento.getCategoriaId(), BigDecimal.ZERO))).toList();
    }

    private static Orcamento novo(String usuarioId, String categoriaId, String mes, BigDecimal valorLimite,
            Instant agora) {
        var orcamento = new Orcamento();
        orcamento.setUsuarioId(usuarioId);
        orcamento.setCategoriaId(categoriaId);
        orcamento.setMes(mes);
        orcamento.setValorLimite(duasCasas(valorLimite));
        orcamento.setCriadoEm(agora);
        orcamento.setAtualizadoEm(agora);
        return orcamento;
    }

    private static Map<String, Referencia> referencias(List<Categoria> lista) {
        return lista.stream().collect(Collectors.toMap(Categoria::getId, OrcamentoService::referencia,
                (primeira, segunda) -> primeira));
    }

    private static Referencia referencia(Categoria categoria) {
        return new Referencia(categoria.getId(), categoria.getNome());
    }

    private static BigDecimal duasCasas(BigDecimal valor) {
        return valor.setScale(2, RoundingMode.HALF_EVEN);
    }

    private Instant agora() {
        return relogio.instant().truncatedTo(ChronoUnit.MILLIS);
    }

    private static RecursoNaoEncontradoException naoEncontrado() {
        return new RecursoNaoEncontradoException("Orçamento não encontrado.");
    }

    private static ConflitoException jaExiste() {
        return new ConflitoException("Já existe um orçamento para esta categoria neste mês.");
    }
}
