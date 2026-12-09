package com.br.minhagranaapi.lancamento.service;

import com.br.minhagranaapi.categoria.service.CategoriaService;
import com.br.minhagranaapi.conta.service.ContaService;
import com.br.minhagranaapi.lancamento.domain.EscopoDaExclusao;
import com.br.minhagranaapi.lancamento.domain.Lancamento;
import com.br.minhagranaapi.lancamento.domain.LancamentoDetalhado;
import com.br.minhagranaapi.lancamento.domain.Ordenacao;
import com.br.minhagranaapi.lancamento.domain.PeriodoEFiltros;
import com.br.minhagranaapi.lancamento.domain.Referencia;
import com.br.minhagranaapi.lancamento.domain.TipoLancamento;
import com.br.minhagranaapi.lancamento.domain.Totais;
import com.br.minhagranaapi.lancamento.repository.LancamentoRepository;
import com.br.minhagranaapi.shared.erro.CamposInvalidosException;
import com.br.minhagranaapi.shared.erro.CamposInvalidosException.CampoInvalido;
import com.br.minhagranaapi.shared.erro.RecursoNaoEncontradoException;
import com.br.minhagranaapi.shared.erro.RegraDeNegocioException;
import com.br.minhagranaapi.shared.persistencia.TransacoesMongo;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import org.bson.types.ObjectId;
import org.springframework.stereotype.Service;

/**
 * Receitas e despesas (HU-10). Confere a propriedade da categoria e da conta antes de qualquer regra (RNF02),
 * depois a conta arquivada (RN07), a categoria desativada e o tipo da categoria (RN09). Pendente (pago = false) não entra no saldo
 * até ser pago (RN04); o saldo é calculado pela agregação das contas.
 */
@Service
public class LancamentoService {

    /** Fuso do "mês atual" da API (parâmetro Mes do contrato). */
    private static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");

    private final LancamentoRepository lancamentos;
    private final ContaService contas;
    private final CategoriaService categorias;
    private final TransacoesMongo transacoes;
    private final Clock relogio;

    public LancamentoService(LancamentoRepository lancamentos, ContaService contas, CategoriaService categorias,
            TransacoesMongo transacoes, Clock relogio) {
        this.lancamentos = lancamentos;
        this.contas = contas;
        this.categorias = categorias;
        this.transacoes = transacoes;
        this.relogio = relogio;
    }

    public LancamentoDetalhado criar(String usuarioId, NovoLancamento dados) {
        var categoria = categorias.exigirVisivel(usuarioId, dados.categoriaId());
        var conta = contas.exigirContaQueAceitaLancamentos(usuarioId, dados.contaId());
        exigirAtiva(categoria.isAtiva());
        exigirMesmoTipo(categoria.getTipo().name(), dados.tipo());
        if (dados.parcelas() != null) {
            // Decisão P3 do MG-57: o parcelamento (RN11) chega no MG-73, que remove este 422.
            throw new RegraDeNegocioException("Parcelamento ainda não disponível");
        }

        var agora = relogio.instant().truncatedTo(ChronoUnit.MILLIS);
        var lancamento = new Lancamento();
        lancamento.setUsuarioId(usuarioId);
        lancamento.setContaId(conta.getId());
        lancamento.setCategoriaId(categoria.getId());
        lancamento.setTipo(dados.tipo());
        lancamento.setDescricao(dados.descricao().strip());
        lancamento.setValor(dados.valor().setScale(2, RoundingMode.HALF_EVEN));
        lancamento.setData(dados.data().toString());
        lancamento.setPago(dados.pago());
        lancamento.setObservacao(dados.observacao());
        lancamento.setCriadoEm(agora);
        lancamento.setAtualizadoEm(agora);
        var criado = lancamentos.inserir(lancamento);
        return new LancamentoDetalhado(criado, new Referencia(conta.getId(), conta.getNome()),
                new Referencia(categoria.getId(), categoria.getNome()));
    }

    /**
     * Edita os campos obrigatórios do lançamento (HU-12). Confere lançamento, categoria e conta do usuário antes das
     * regras (RNF02). O saldo das contas envolvidas é recalculado pela agregação, inclusive na troca de conta (RN04).
     */
    public LancamentoDetalhado editar(String usuarioId, String id, EdicaoDeLancamento dados) {
        var lancamento = exigirLancamento(usuarioId, id);
        var categoria = categorias.exigirVisivel(usuarioId, dados.categoriaId());
        var conta = contas.exigirConta(usuarioId, dados.contaId());
        if (lancamento.getTipo() == TipoLancamento.TRANSFERENCIA_SAIDA
                || lancamento.getTipo() == TipoLancamento.TRANSFERENCIA_ENTRADA) {
            throw new RegraDeNegocioException("Lados de transferência não são editados por aqui.");
        }
        // Decisões D2 e D3 do MG-65: só a troca para conta arquivada ou categoria desativada é barrada.
        if (!conta.getId().equals(lancamento.getContaId()) && conta.isArquivada()) {
            throw new RegraDeNegocioException("A conta está arquivada e não aceita lançamentos.");
        }
        if (!categoria.getId().equals(lancamento.getCategoriaId())) {
            exigirAtiva(categoria.isAtiva());
        }
        exigirMesmoTipo(categoria.getTipo().name(), lancamento.getTipo());

        lancamento.setDescricao(dados.descricao().strip());
        lancamento.setValor(dados.valor().setScale(2, RoundingMode.HALF_EVEN));
        lancamento.setData(dados.data().toString());
        lancamento.setContaId(conta.getId());
        lancamento.setCategoriaId(categoria.getId());
        if (dados.pago() != null) {
            lancamento.setPago(dados.pago());
        }
        if (dados.observacaoInformada()) {
            lancamento.setObservacao(dados.observacao());
        }
        lancamento.setAtualizadoEm(relogio.instant().truncatedTo(ChronoUnit.MILLIS));
        var editado = lancamentos.atualizar(lancamento);
        if (editado == null) {
            throw naoEncontrado();
        }
        return new LancamentoDetalhado(editado, new Referencia(conta.getId(), conta.getNome()),
                new Referencia(categoria.getId(), categoria.getNome()));
    }

    /**
     * Exclui o lançamento do usuário. Um lado de transferência exclui os dois lançamentos do mesmo transferenciaId
     * numa transação, e o saldo das duas contas se ajusta pela agregação (RN10, decisão D7 do MG-65).
     */
    public void excluir(String usuarioId, String id) {
        excluir(usuarioId, id, EscopoDaExclusao.ESTA);
    }

    public void excluir(String usuarioId, String id, EscopoDaExclusao escopo) {
        var lancamento = exigirLancamento(usuarioId, id);
        var removidos = lancamento.getTransferenciaId() == null
                ? (lancamentos.remover(usuarioId, id) ? 1L : 0L)
                : transacoes.executar(() -> lancamentos.removerPar(usuarioId, lancamento.getTransferenciaId()));
        if (removidos == 0) {
            throw naoEncontrado();
        }
    }

    public LancamentoDetalhado detalharLancamento(String usuarioId, String id) {
        return detalhar(usuarioId, exigirLancamento(usuarioId, id));
    }

    /** Lançamento do usuário; 404 se não existir ou for de outro (RN05). */
    public Lancamento exigirLancamento(String usuarioId, String id) {
        if (!ObjectId.isValid(id)) {
            throw naoEncontrado();
        }
        return lancamentos.buscar(usuarioId, id).orElseThrow(LancamentoService::naoEncontrado);
    }

    /** Marca como pago; a data enviada substitui a do lançamento, e sem data ela não muda (decisão P1 do MG-57). */
    public LancamentoDetalhado pagar(String usuarioId, String id, LocalDate data) {
        if (!ObjectId.isValid(id)) {
            throw naoEncontrado();
        }
        var novaData = data == null ? null : data.toString();
        var pago = lancamentos.marcarPago(usuarioId, id, novaData, relogio.instant().truncatedTo(ChronoUnit.MILLIS));
        if (pago == null) {
            throw naoEncontrado();
        }
        return detalhar(usuarioId, pago);
    }

    /**
     * Lista do período (padrão: mês atual em São Paulo), com filtros combinados e paginação (HU-11). Os totais
     * seguem o filtro inteiro: sem pago, somam pagos e pendentes; transferências ficam fora (decisão P1 do MG-61).
     */
    public PaginaDeLancamentos listar(String usuarioId, FiltroDeLancamentos filtro, Ordenacao ordem, int pagina,
            int tamanho) {
        var filtros = resolver(filtro);
        var total = lancamentos.contar(usuarioId, filtros);
        var itens = lancamentos.listar(usuarioId, filtros, ordem, pagina, tamanho);
        var nomesDasContas = lancamentos.nomesDasContas(usuarioId,
                itens.stream().map(Lancamento::getContaId).collect(Collectors.toSet()));
        var nomesDasCategorias = lancamentos.nomesDasCategorias(usuarioId, itens.stream()
                .map(Lancamento::getCategoriaId).filter(Objects::nonNull).collect(Collectors.toSet()));
        var conteudo = itens.stream().map(item -> new LancamentoDetalhado(item,
                new Referencia(item.getContaId(), nomesDasContas.get(item.getContaId())),
                item.getCategoriaId() == null ? null
                        : new Referencia(item.getCategoriaId(), nomesDasCategorias.get(item.getCategoriaId()))))
                .toList();
        var paginas = (int) ((total + tamanho - 1) / tamanho);
        var somas = lancamentos.somar(usuarioId, filtros);
        var receitas = somas[0].setScale(2, RoundingMode.HALF_EVEN);
        var despesas = somas[1].setScale(2, RoundingMode.HALF_EVEN);
        return new PaginaDeLancamentos(conteudo, pagina, tamanho, total, paginas,
                new Totais(receitas, despesas, receitas.subtract(despesas)));
    }

    private PeriodoEFiltros resolver(FiltroDeLancamentos filtro) {
        var mesAtual = YearMonth.now(relogio.withZone(FUSO));
        var inicio = filtro.inicio() != null ? filtro.inicio() : mesAtual.atDay(1);
        var fim = filtro.fim() != null ? filtro.fim() : mesAtual.atEndOfMonth();
        if (inicio.isAfter(fim)) {
            throw new CamposInvalidosException(List.of(new CampoInvalido("fim", "não pode ser anterior a inicio")));
        }
        var busca = filtro.busca() == null || filtro.busca().isBlank() ? null : filtro.busca().strip();
        return new PeriodoEFiltros(inicio.toString(), fim.toString(), filtro.contaId(), filtro.categoriaId(),
                filtro.tipo(), filtro.pago(), busca);
    }

    private LancamentoDetalhado detalhar(String usuarioId, Lancamento lancamento) {
        var conta = contas.exigirConta(usuarioId, lancamento.getContaId());
        Referencia categoria = null;
        if (lancamento.getCategoriaId() != null) {
            var encontrada = categorias.exigirVisivel(usuarioId, lancamento.getCategoriaId());
            categoria = new Referencia(encontrada.getId(), encontrada.getNome());
        }
        return new LancamentoDetalhado(lancamento, new Referencia(conta.getId(), conta.getNome()), categoria);
    }

    /** Categoria desativada não recebe lançamentos (decisão P2 do MG-57 e D3 do MG-65). */
    private static void exigirAtiva(boolean ativa) {
        if (!ativa) {
            throw new RegraDeNegocioException("A categoria está desativada e não aceita lançamentos.");
        }
    }

    /** RN09: o tipo da categoria (RECEITA/DESPESA) deve ser igual ao do lançamento. */
    private static void exigirMesmoTipo(String tipoDaCategoria, TipoLancamento tipoDoLancamento) {
        if (!tipoDaCategoria.equals(tipoDoLancamento.name())) {
            throw new RegraDeNegocioException("O tipo da categoria deve ser igual ao do lançamento.");
        }
    }

    private static RecursoNaoEncontradoException naoEncontrado() {
        return new RecursoNaoEncontradoException("Lançamento não encontrado.");
    }
}
