package com.br.minhagranaapi.relatorio.domain;

import java.math.BigDecimal;

/** Receitas e despesas pagas de um mês (AAAA-MM). */
public record TotaisDoMes(String mes, BigDecimal receitas, BigDecimal despesas) {
}
