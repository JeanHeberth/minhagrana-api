package com.br.minhagranaapi.lancamento.api;

import com.br.minhagranaapi.lancamento.domain.LancamentoDetalhado;
import com.br.minhagranaapi.lancamento.domain.Referencia;
import com.br.minhagranaapi.lancamento.domain.TipoLancamento;
import com.br.minhagranaapi.orcamento.domain.AlertaOrcamento;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * Schema Lancamento do contrato. alertaOrcamento (MG-81) só aparece no POST e no PUT, quando o lançamento muda o status do orçamento.
 */
public record LancamentoResponse(String id, TipoLancamento tipo, String descricao, BigDecimal valor, String data,
        boolean pago, String observacao, Referencia conta, Referencia categoria, String transferenciaId,
        ParcelamentoResponse parcelamento, @JsonInclude(JsonInclude.Include.NON_NULL) AlertaOrcamento alertaOrcamento,
        Instant criadoEm, Instant atualizadoEm) {

    public static LancamentoResponse de(LancamentoDetalhado item) {
        return de(item, null);
    }

    public static LancamentoResponse de(LancamentoDetalhado item, AlertaOrcamento alerta) {
        var lancamento = item.lancamento();
        return new LancamentoResponse(lancamento.getId(), lancamento.getTipo(), lancamento.getDescricao(),
                lancamento.getValor(), lancamento.getData(), lancamento.isPago(), lancamento.getObservacao(),
                item.conta(), item.categoria(), lancamento.getTransferenciaId(),
                ParcelamentoResponse.de(lancamento.getParcelamento()), alerta, lancamento.getCriadoEm(),
                lancamento.getAtualizadoEm());
    }
}
