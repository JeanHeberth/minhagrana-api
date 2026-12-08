package com.br.minhagranaapi.conta.api;

import com.br.minhagranaapi.conta.domain.ContaComSaldo;
import com.br.minhagranaapi.conta.domain.TipoConta;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.time.Instant;

/** Schema Conta do contrato. O saldo atual é calculado pela API (RN04); a cor só aparece quando existe. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ContaResponse(String id, String nome, TipoConta tipo, BigDecimal saldoInicial, BigDecimal saldoAtual,
        String cor, boolean arquivada, Instant criadoEm, Instant atualizadoEm) {

    public static ContaResponse de(ContaComSaldo item) {
        var conta = item.conta();
        return new ContaResponse(conta.getId(), conta.getNome(), conta.getTipo(), conta.getSaldoInicial(),
                item.saldoAtual(), conta.getCor(), conta.isArquivada(), conta.getCriadoEm(), conta.getAtualizadoEm());
    }
}
