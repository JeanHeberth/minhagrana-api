package com.br.minhagranaapi.relatorio.api;

import com.br.minhagranaapi.lancamento.api.LancamentoResponse;
import com.br.minhagranaapi.orcamento.api.OrcamentoResponse;
import com.br.minhagranaapi.relatorio.service.Dashboard;
import com.br.minhagranaapi.relatorio.service.RelatorioDeCategorias;
import java.math.BigDecimal;
import java.util.List;

/** Schema Dashboard do contrato (HU-17). */
public record DashboardResponse(String mes, BigDecimal saldoTotal, BigDecimal receitas, BigDecimal despesas,
        BigDecimal resultado, List<RelatorioDeCategorias.Item> despesasPorCategoria,
        List<LancamentoResponse> ultimosLancamentos, List<OrcamentoResponse> alertas) {

    public static DashboardResponse de(Dashboard dashboard) {
        return new DashboardResponse(dashboard.mes(), dashboard.saldoTotal(), dashboard.receitas(),
                dashboard.despesas(), dashboard.resultado(), dashboard.despesasPorCategoria(),
                dashboard.ultimosLancamentos().stream().map(LancamentoResponse::de).toList(),
                dashboard.alertas().stream().map(OrcamentoResponse::de).toList());
    }
}
