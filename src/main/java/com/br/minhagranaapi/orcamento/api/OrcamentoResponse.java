package com.br.minhagranaapi.orcamento.api;

import com.br.minhagranaapi.lancamento.domain.Referencia;
import com.br.minhagranaapi.orcamento.domain.OrcamentoComGasto;
import com.br.minhagranaapi.orcamento.domain.StatusOrcamento;
import java.math.BigDecimal;

/** Schema Orcamento do contrato: limite, gasto do mês (pagas e pendentes), percentual e status (RN13). */
public record OrcamentoResponse(String id, Referencia categoria, String mes, BigDecimal valorLimite, BigDecimal gasto,
        BigDecimal percentual, StatusOrcamento status) {

    public static OrcamentoResponse de(OrcamentoComGasto item) {
        var orcamento = item.orcamento();
        return new OrcamentoResponse(orcamento.getId(), item.categoria(), orcamento.getMes(),
                orcamento.getValorLimite(), item.gasto(), item.percentual(), item.status());
    }
}
