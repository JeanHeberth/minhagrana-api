package com.br.minhagranaapi.relatorio.service;

import java.math.BigDecimal;

public record MesDaEvolucao(String mes, BigDecimal receitas, BigDecimal despesas, BigDecimal resultado) {
}
