package com.br.minhagranaapi.relatorio.service;

import com.br.minhagranaapi.lancamento.domain.LancamentoDetalhado;
import com.br.minhagranaapi.orcamento.domain.OrcamentoComGasto;
import java.math.BigDecimal;
import java.util.List;

/** Resumo do mês da HU-17: totais pagos, despesas por categoria, últimos lançamentos e alertas de orçamento. */
public record Dashboard(String mes, BigDecimal saldoTotal, BigDecimal receitas, BigDecimal despesas,
        BigDecimal resultado, List<RelatorioDeCategorias.Item> despesasPorCategoria,
        List<LancamentoDetalhado> ultimosLancamentos, List<OrcamentoComGasto> alertas) {
}
