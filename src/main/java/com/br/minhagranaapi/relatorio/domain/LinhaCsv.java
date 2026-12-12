package com.br.minhagranaapi.relatorio.domain;

import com.br.minhagranaapi.lancamento.domain.TipoLancamento;
import java.math.BigDecimal;

/** Uma linha do CSV: data em AAAA-MM-DD; conta e categoria já com o nome (categoria pode ser nula). */
public record LinhaCsv(String data, String descricao, String conta, String categoria, TipoLancamento tipo,
        BigDecimal valor, boolean pago) {
}
