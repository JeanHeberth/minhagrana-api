package com.br.minhagranaapi.lancamento.service;

import com.br.minhagranaapi.lancamento.domain.TipoLancamento;
import java.math.BigDecimal;
import java.time.LocalDate;

/** Dados de criação de receita ou despesa, já validados na fronteira HTTP (RN03, RN11, RN14). Parcelas nulo = à vista. */
public record NovoLancamento(TipoLancamento tipo, String descricao, BigDecimal valor, LocalDate data,
        String contaId, String categoriaId, boolean pago, String observacao, Integer parcelas) {
}
