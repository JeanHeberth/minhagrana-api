package com.br.minhagranaapi.conta.service;

import com.br.minhagranaapi.conta.domain.TipoConta;
import java.math.BigDecimal;

/** Dados de criação e edição da conta, já validados na fronteira HTTP. */
public record DadosDaConta(String nome, TipoConta tipo, BigDecimal saldoInicial, String cor) {
}
