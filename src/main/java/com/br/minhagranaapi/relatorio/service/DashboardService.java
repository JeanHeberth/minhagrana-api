package com.br.minhagranaapi.relatorio.service;

import com.br.minhagranaapi.categoria.domain.TipoCategoria;
import com.br.minhagranaapi.conta.domain.ContaComSaldo;
import com.br.minhagranaapi.conta.service.ContaService;
import com.br.minhagranaapi.lancamento.service.LancamentoService;
import com.br.minhagranaapi.orcamento.domain.OrcamentoComGasto;
import com.br.minhagranaapi.orcamento.domain.StatusOrcamento;
import com.br.minhagranaapi.orcamento.service.OrcamentoService;
import com.br.minhagranaapi.relatorio.domain.TotaisDoMes;
import com.br.minhagranaapi.relatorio.repository.RelatorioRepository;
import com.br.minhagranaapi.shared.erro.CamposInvalidosException;
import com.br.minhagranaapi.shared.erro.CamposInvalidosException.CampoInvalido;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * Dashboard do mês (HU-17). Receitas, despesas e categorias somam só lançamentos pagos, sem transferências (RN10); o
 * saldo total é o saldo atual das contas não arquivadas e não depende do mês (RN04); os últimos 5 são do mês, pagos
 * e pendentes; os alertas são os orçamentos do mês em ATENCAO ou ESTOURADO (RN13). Cada bloco é uma consulta
 * agregada, sem laço de consultas.
 */
@Service
public class DashboardService {

    private static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");
    private static final int ULTIMOS = 5;

    private final RelatorioService relatorios;
    private final RelatorioRepository repositorio;
    private final ContaService contas;
    private final OrcamentoService orcamentos;
    private final LancamentoService lancamentos;
    private final Clock relogio;

    public DashboardService(RelatorioService relatorios, RelatorioRepository repositorio, ContaService contas,
            OrcamentoService orcamentos, LancamentoService lancamentos, Clock relogio) {
        this.relatorios = relatorios;
        this.repositorio = repositorio;
        this.contas = contas;
        this.orcamentos = orcamentos;
        this.lancamentos = lancamentos;
        this.relogio = relogio;
    }

    public Dashboard obter(String usuarioId, String mes) {
        var alvo = resolver(mes);
        var texto = alvo.toString();
        var totais = repositorio.totaisPorMes(usuarioId, texto, texto).stream().findFirst()
                .orElse(new TotaisDoMes(texto, BigDecimal.ZERO, BigDecimal.ZERO));
        var receitas = duasCasas(totais.receitas());
        var despesas = duasCasas(totais.despesas());
        var categorias = relatorios.categorias(usuarioId, alvo.atDay(1), alvo.atEndOfMonth(), TipoCategoria.DESPESA);
        var saldoTotal = contas.listar(usuarioId, false).stream().map(ContaComSaldo::saldoAtual)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return new Dashboard(texto, duasCasas(saldoTotal), receitas, despesas, receitas.subtract(despesas),
                categorias.itens(), lancamentos.ultimosDoMes(usuarioId, alvo, ULTIMOS), alertas(usuarioId, texto));
    }

    private List<OrcamentoComGasto> alertas(String usuarioId, String mes) {
        return orcamentos.listar(usuarioId, mes).stream()
                .filter(orcamento -> orcamento.status() != StatusOrcamento.OK)
                .sorted(Comparator.comparing(OrcamentoComGasto::percentual).reversed()
                        .thenComparing(orcamento -> String.valueOf(orcamento.categoria().nome())))
                .toList();
    }

    private YearMonth resolver(String mes) {
        if (mes == null) {
            return YearMonth.now(relogio.withZone(FUSO));
        }
        try {
            return YearMonth.parse(mes);
        } catch (DateTimeParseException invalido) {
            throw new CamposInvalidosException(List.of(new CampoInvalido("mes", "deve estar no formato AAAA-MM")));
        }
    }

    private static BigDecimal duasCasas(BigDecimal valor) {
        return valor.setScale(2, RoundingMode.HALF_UP);
    }
}
