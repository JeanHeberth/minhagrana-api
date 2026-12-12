package com.br.minhagranaapi.lancamento.service;

import com.br.minhagranaapi.categoria.domain.Categoria;
import com.br.minhagranaapi.categoria.service.CategoriaService;
import com.br.minhagranaapi.conta.domain.Conta;
import com.br.minhagranaapi.conta.service.ContaService;
import com.br.minhagranaapi.lancamento.domain.EscopoDaExclusao;
import com.br.minhagranaapi.lancamento.domain.Lancamento;
import com.br.minhagranaapi.lancamento.domain.LancamentoDetalhado;
import com.br.minhagranaapi.lancamento.domain.Ordenacao;
import com.br.minhagranaapi.lancamento.domain.Parcelamento;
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
import com.br.minhagranaapi.shared.validacao.DataRn14Validator;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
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
    private static final int LIMITE_DA_DESCRICAO = 120;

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
        var agora = relogio.instant().truncatedTo(ChronoUnit.MILLIS);
        if (dados.parcelas() != null) {
            return criarParcelas(usuarioId, dados, conta, categoria, agora);
        }
        var lancamento = novo(usuarioId, dados, conta, categoria, agora);
        var criado = lancamentos.inserir(lancamento);
        return new LancamentoDetalhado(criado, new Referencia(conta.getId(), conta.getNome()),
                new Referencia(categoria.getId(), categoria.getNome()));
    }

    private static Lancamento novo(String usuarioId, NovoLancamento dados, Conta conta, Categoria categoria,
            Instant agora) {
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
        return lancamento;
    }

    /**
     * Parcelamento (RN11): o valor é o total, dividido em parcelas truncadas em centavos, com o resto na última. A
     * parcela i vence D + (i-1) meses, sempre a partir de D (último dia do mês quando o dia não existe), e a RN14 vale
     * para todas. Só a primeira parcela segue o pago enviado. Tudo ou nada, numa transação; devolve a primeira.
     */
    private LancamentoDetalhado criarParcelas(String usuarioId, NovoLancamento dados, Conta conta,
            Categoria categoria, Instant agora) {
        var total = dados.parcelas();
        var descricao = dados.descricao().strip();
        var valor = dados.valor().setScale(2, RoundingMode.HALF_EVEN);
        var erros = new ArrayList<CampoInvalido>();
        if (!DataRn14Validator.dentroDoLimite(dados.data(), relogio)
                || !DataRn14Validator.dentroDoLimite(dados.data().plusMonths(total - 1L), relogio)) {
            erros.add(new CampoInvalido("data", "todas as parcelas devem estar entre 2000-01-01 e hoje + 5 anos"));
        }
        if (valor.movePointRight(2).compareTo(BigDecimal.valueOf(total)) < 0) {
            erros.add(new CampoInvalido("valor", "deve render ao menos 0,01 por parcela"));
        }
        if (descricao.length() + sufixo(total, total).length() > LIMITE_DA_DESCRICAO) {
            erros.add(new CampoInvalido("descricao", "com o sufixo da parcela, deve ter no máximo 120 caracteres"));
        }
        if (!erros.isEmpty()) {
            throw new CamposInvalidosException(erros);
        }

        var base = valor.divide(BigDecimal.valueOf(total), 2, RoundingMode.DOWN);
        var grupo = new ObjectId().toHexString();
        var parcelas = new ArrayList<Lancamento>(total);
        for (var numero = 1; numero <= total; numero++) {
            var parcela = novo(usuarioId, dados, conta, categoria, agora);
            parcela.setDescricao(descricao + sufixo(numero, total));
            parcela.setValor(numero == total ? valor.subtract(base.multiply(BigDecimal.valueOf(total - 1L))) : base);
            parcela.setData(dados.data().plusMonths(numero - 1L).toString());
            parcela.setPago(numero == 1 && dados.pago());
            parcela.setParcelamento(new Parcelamento(grupo, numero, total));
            parcelas.add(parcela);
        }
        var criadas = transacoes.executar(() -> lancamentos.inserirTodos(parcelas));
        return new LancamentoDetalhado(criadas.get(0), new Referencia(conta.getId(), conta.getNome()),
                new Referencia(categoria.getId(), categoria.getNome()));
    }

    private static String sufixo(int numero, int total) {
        return " (" + numero + "/" + total + ")";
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
        var removidos = lancamento.getTransferenciaId() != null
                ? transacoes.executar(() -> lancamentos.removerPar(usuarioId, lancamento.getTransferenciaId()))
                : removerComEscopo(usuarioId, lancamento, escopo);
        if (removidos == 0) {
            throw naoEncontrado();
        }
    }

    /** ESTA (padrão e único escopo fora de parcelas) remove um; FUTURAS, do número da parcela em diante; TODAS, o grupo. */
    private long removerComEscopo(String usuarioId, Lancamento lancamento, EscopoDaExclusao escopo) {
        var parcelamento = lancamento.getParcelamento();
        if (parcelamento == null || escopo == null || escopo == EscopoDaExclusao.ESTA) {
            return lancamentos.remover(usuarioId, lancamento.getId()) ? 1L : 0L;
        }
        var aPartirDe = escopo == EscopoDaExclusao.FUTURAS ? parcelamento.numero() : 0;
        return transacoes.executar(() -> lancamentos.removerParcelas(usuarioId, parcelamento.grupoId(), aPartirDe));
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

    /** Últimos lançamentos de RECEITA e DESPESA do mês, pagos e pendentes, por data e id decrescentes. */
    public List<LancamentoDetalhado> ultimosDoMes(String usuarioId, YearMonth mes, int limite) {
        var itens = lancamentos.ultimosDoMovimento(usuarioId, mes.atDay(1).toString(), mes.atEndOfMonth().toString(),
                limite);
        var nomesDasContas = lancamentos.nomesDasContas(usuarioId,
                itens.stream().map(Lancamento::getContaId).collect(Collectors.toSet()));
        var nomesDasCategorias = lancamentos.nomesDasCategorias(usuarioId, itens.stream()
                .map(Lancamento::getCategoriaId).filter(Objects::nonNull).collect(Collectors.toSet()));
        return itens.stream().map(item -> new LancamentoDetalhado(item,
                new Referencia(item.getContaId(), nomesDasContas.get(item.getContaId())),
                item.getCategoriaId() == null ? null
                        : new Referencia(item.getCategoriaId(), nomesDasCategorias.get(item.getCategoriaId()))))
                .toList();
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
