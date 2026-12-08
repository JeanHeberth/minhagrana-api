package com.br.minhagranaapi.conta.domain;

import java.math.BigDecimal;

/** Conta com o saldo atual calculado pela API (RN04). */
public record ContaComSaldo(Conta conta, BigDecimal saldoAtual) {
}
