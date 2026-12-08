package com.br.minhagranaapi.lancamento.service;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Campos obrigatórios do PUT /lancamentos/{id} (LancamentoUpdateRequest), já validados na fronteira (RN03, RN14). */
public record EdicaoDeLancamento(String descricao, BigDecimal valor, LocalDate data, String contaId,
        String categoriaId) {
}
