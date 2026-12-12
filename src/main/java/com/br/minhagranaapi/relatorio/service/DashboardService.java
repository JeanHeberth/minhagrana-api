package com.br.minhagranaapi.relatorio.service;

import com.br.minhagranaapi.conta.service.ContaService;
import com.br.minhagranaapi.lancamento.service.LancamentoService;
import com.br.minhagranaapi.orcamento.service.OrcamentoService;
import com.br.minhagranaapi.relatorio.repository.RelatorioRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.util.List;

/** Dashboard do mês (HU-17). */
public class DashboardService {

    public DashboardService(RelatorioService relatorios, RelatorioRepository repositorio, ContaService contas,
            OrcamentoService orcamentos, LancamentoService lancamentos, Clock relogio) {
    }

    public Dashboard obter(String usuarioId, String mes) {
        return new Dashboard("", BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, List.of(),
                List.of(), List.of());
    }
}
