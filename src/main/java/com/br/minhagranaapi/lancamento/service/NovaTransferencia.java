package com.br.minhagranaapi.lancamento.service;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Dados do POST /transferencias, já validados na fronteira HTTP (RN03, RN14). Descrição nula, vazia ou em branco usa o padrão. */
public record NovaTransferencia(String contaOrigemId, String contaDestinoId, BigDecimal valor, LocalDate data,
        String descricao) {
}
