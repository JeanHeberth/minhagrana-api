package com.br.minhagranaapi.orcamento.domain;

import java.math.BigDecimal;

/** Schema AlertaOrcamento do contrato: categoria (nome), percentual do limite e status (RN13). */
public record AlertaOrcamento(String categoria, BigDecimal percentual, StatusOrcamento status) {
}
