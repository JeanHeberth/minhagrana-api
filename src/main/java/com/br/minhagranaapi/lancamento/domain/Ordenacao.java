package com.br.minhagranaapi.lancamento.domain;

import java.util.Arrays;
import java.util.Optional;

/** Ordenações do parâmetro sort de GET /lancamentos (contrato). O padrão é data,desc (HU-11). */
public enum Ordenacao {
    DATA_DESC("data,desc", "data", false),
    DATA_ASC("data,asc", "data", true),
    VALOR_DESC("valor,desc", "valor", false),
    VALOR_ASC("valor,asc", "valor", true),
    DESCRICAO_ASC("descricao,asc", "descricao", true);

    private final String valor;
    private final String campo;
    private final boolean crescente;

    Ordenacao(String valor, String campo, boolean crescente) {
        this.valor = valor;
        this.campo = campo;
        this.crescente = crescente;
    }

    public static Optional<Ordenacao> de(String valor) {
        return Arrays.stream(values()).filter(ordem -> ordem.valor.equals(valor)).findFirst();
    }

    public String valor() {
        return valor;
    }

    public String campo() {
        return campo;
    }

    public boolean crescente() {
        return crescente;
    }
}
