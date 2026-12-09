package com.br.minhagranaapi.lancamento.api;

import com.br.minhagranaapi.lancamento.domain.LancamentoDetalhado;
import com.br.minhagranaapi.lancamento.domain.Referencia;
import com.br.minhagranaapi.lancamento.domain.TipoLancamento;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * Schema Lancamento do contrato. Apenas alertaOrcamento (MG-81) ainda está pendente.
 */
public record LancamentoResponse(String id, TipoLancamento tipo, String descricao, BigDecimal valor, String data,
        boolean pago, String observacao, Referencia conta, Referencia categoria, String transferenciaId,
        ParcelamentoResponse parcelamento,
        Instant criadoEm, Instant atualizadoEm) {

    public static LancamentoResponse de(LancamentoDetalhado item) {
        var lancamento = item.lancamento();
        return new LancamentoResponse(lancamento.getId(), lancamento.getTipo(), lancamento.getDescricao(),
                lancamento.getValor(), lancamento.getData(), lancamento.isPago(), lancamento.getObservacao(),
                item.conta(), item.categoria(), lancamento.getTransferenciaId(),
                ParcelamentoResponse.de(lancamento.getParcelamento()), lancamento.getCriadoEm(),
                lancamento.getAtualizadoEm());
    }
}
