package com.br.minhagranaapi.orcamento.api;

/** Formato AAAA-MM do schema Mes do contrato. */
final class Meses {

    static final String PADRAO = "^\\d{4}-(0[1-9]|1[0-2])$";
    static final String MENSAGEM = "deve estar no formato AAAA-MM";

    private Meses() {
    }
}
