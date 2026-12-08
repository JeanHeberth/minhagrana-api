package com.br.minhagranaapi.lancamento.service;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Dados do PUT /lancamentos/{id} (LancamentoUpdateRequest), já validados na fronteira (RN03, RN14). Pago nulo e
 * observação não informada mantêm o valor atual; observação informada como nula limpa o campo (decisão D4 do MG-65).
 */
public record EdicaoDeLancamento(String descricao, BigDecimal valor, LocalDate data, String contaId,
        String categoriaId, Boolean pago, boolean observacaoInformada, String observacao) {

    public EdicaoDeLancamento(String descricao, BigDecimal valor, LocalDate data, String contaId, String categoriaId) {
        this(descricao, valor, data, contaId, categoriaId, null, false, null);
    }
}
