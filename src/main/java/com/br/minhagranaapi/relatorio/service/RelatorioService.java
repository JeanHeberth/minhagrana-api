package com.br.minhagranaapi.relatorio.service;

import com.br.minhagranaapi.categoria.domain.TipoCategoria;
import com.br.minhagranaapi.lancamento.domain.Referencia;
import com.br.minhagranaapi.relatorio.domain.CsvDeLancamentos;
import com.br.minhagranaapi.relatorio.domain.TotaisDoMes;
import com.br.minhagranaapi.relatorio.repository.RelatorioRepository;
import com.br.minhagranaapi.shared.erro.CamposInvalidosException;
import com.br.minhagranaapi.shared.erro.CamposInvalidosException.CampoInvalido;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

/**
 * Relatórios da HU-18. Categorias e evolução somam só lançamentos pagos, sem transferências; o CSV traz pagos e
 * pendentes, também sem transferências. O mês atual segue America/Sao_Paulo.
 */
@Service
public class RelatorioService {

    private static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");
    private static final BigDecimal CEM = BigDecimal.valueOf(100);
    private static final int MESES_PADRAO = 6;

    private final RelatorioRepository relatorios;
    private final Clock relogio;

    public RelatorioService(RelatorioRepository relatorios, Clock relogio) {
        this.relatorios = relatorios;
        this.relogio = relogio;
    }

    public RelatorioDeCategorias categorias(String usuarioId, LocalDate inicio, LocalDate fim, TipoCategoria tipo) {
        var periodo = periodo(inicio, fim);
        var tipoEfetivo = tipo == null ? TipoCategoria.DESPESA : tipo;
        var totais = relatorios.totaisPorCategoria(usuarioId, tipoEfetivo, periodo[0].toString(),
                periodo[1].toString());
        var total = totais.stream().map(t -> t.valor()).reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
        var nomes = relatorios.nomesDasCategorias(usuarioId, totais.stream().map(t -> t.categoriaId()).toList());
        var itens = totais.stream()
                .map(t -> new RelatorioDeCategorias.Item(new Referencia(t.categoriaId(), nomes.get(t.categoriaId())),
                        t.valor().setScale(2, RoundingMode.HALF_UP), percentual(t.valor(), total)))
                .sorted(Comparator.comparing(RelatorioDeCategorias.Item::valor).reversed()
                        .thenComparing(item -> String.valueOf(item.categoria().nome())))
                .toList();
        return new RelatorioDeCategorias(periodo[0], periodo[1], tipoEfetivo, total, itens);
    }

    public List<MesDaEvolucao> evolucao(String usuarioId, Integer meses) {
        var quantidade = meses == null ? MESES_PADRAO : meses;
        if (quantidade != 6 && quantidade != 12) {
            throw new CamposInvalidosException(List.of(new CampoInvalido("meses", "deve ser 6 ou 12")));
        }
        var ultimo = YearMonth.now(relogio.withZone(FUSO));
        var primeiro = ultimo.minusMonths(quantidade - 1L);
        Map<String, TotaisDoMes> porMes = relatorios.totaisPorMes(usuarioId, primeiro.toString(), ultimo.toString())
                .stream().collect(Collectors.toMap(TotaisDoMes::mes, Function.identity()));
        var evolucao = new ArrayList<MesDaEvolucao>();
        for (var mes = primeiro; !mes.isAfter(ultimo); mes = mes.plusMonths(1)) {
            var totais = porMes.get(mes.toString());
            var receitas = totais == null ? BigDecimal.ZERO : totais.receitas();
            var despesas = totais == null ? BigDecimal.ZERO : totais.despesas();
            evolucao.add(new MesDaEvolucao(mes.toString(), receitas.setScale(2, RoundingMode.HALF_UP),
                    despesas.setScale(2, RoundingMode.HALF_UP),
                    receitas.subtract(despesas).setScale(2, RoundingMode.HALF_UP)));
        }
        return evolucao;
    }

    public ExportacaoCsv exportar(String usuarioId, LocalDate inicio, LocalDate fim) {
        var periodo = periodo(inicio, fim);
        var linhas = relatorios.lancamentosDoPeriodo(usuarioId, periodo[0].toString(), periodo[1].toString());
        return new ExportacaoCsv(nomeDoArquivo(periodo[0], periodo[1]), CsvDeLancamentos.formatar(linhas));
    }

    private static String nomeDoArquivo(LocalDate inicio, LocalDate fim) {
        if (YearMonth.from(inicio).equals(YearMonth.from(fim))) {
            return "lancamentos-" + YearMonth.from(inicio) + ".csv";
        }
        return "lancamentos-" + inicio + "_" + fim + ".csv";
    }

    private static BigDecimal percentual(BigDecimal valor, BigDecimal total) {
        return valor.multiply(CEM).divide(total, 2, RoundingMode.HALF_UP);
    }

    /** Resolve o período (padrão: mês atual) e confere que o fim não é anterior ao início. */
    private LocalDate[] periodo(LocalDate inicio, LocalDate fim) {
        var mesAtual = YearMonth.now(relogio.withZone(FUSO));
        var de = inicio != null ? inicio : mesAtual.atDay(1);
        var ate = fim != null ? fim : mesAtual.atEndOfMonth();
        if (de.isAfter(ate)) {
            throw new CamposInvalidosException(List.of(new CampoInvalido("fim", "não pode ser anterior a inicio")));
        }
        return new LocalDate[] {de, ate};
    }
}
