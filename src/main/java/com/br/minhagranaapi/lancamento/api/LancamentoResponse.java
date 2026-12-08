package com.br.minhagranaapi.lancamento.api;

import com.br.minhagranaapi.lancamento.domain.LancamentoDetalhado;
import com.br.minhagranaapi.lancamento.domain.Referencia;
import com.br.minhagranaapi.lancamento.domain.TipoLancamento;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * Schema Lancamento do contrato. transferenciaId (MG-69), parcelamento (MG-73) e alertaOrcamento (MG-81)
 * ainda não são produzidos por este card.
 */
public record LancamentoResponse(String id, TipoLancamento tipo, String descricao, BigDecimal valor, String data,
        boolean pago, String observacao, Referencia conta, Referencia categoria, Instant criadoEm,
        Instant atualizadoEm) {

    public static LancamentoResponse de(LancamentoDetalhado item) {
        var lancamento = item.lancamento();
        return new LancamentoResponse(lancamento.getId(), lancamento.getTipo(), lancamento.getDescricao(),
                lancamento.getValor(), lancamento.getData(), lancamento.isPago(), lancamento.getObservacao(),
                item.conta(), item.categoria(), lancamento.getCriadoEm(), lancamento.getAtualizadoEm());
    }
}
