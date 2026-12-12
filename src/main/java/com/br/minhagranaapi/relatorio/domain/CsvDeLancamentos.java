package com.br.minhagranaapi.relatorio.domain;

import java.util.List;

/** Monta o CSV da exportação (HU-18). */
public final class CsvDeLancamentos {

    private CsvDeLancamentos() {
    }

    public static byte[] formatar(List<LinhaCsv> linhas) {
        throw new UnsupportedOperationException();
    }
}
