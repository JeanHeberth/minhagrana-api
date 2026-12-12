package com.br.minhagranaapi.relatorio.service;

import java.util.Arrays;
import java.util.Objects;

public record ExportacaoCsv(String nomeDoArquivo, byte[] conteudo) {

    @Override
    public boolean equals(Object outro) {
        return outro instanceof ExportacaoCsv that
                && Objects.equals(nomeDoArquivo, that.nomeDoArquivo)
                && Arrays.equals(conteudo, that.conteudo);
    }

    @Override
    public int hashCode() {
        return 31 * Objects.hashCode(nomeDoArquivo) + Arrays.hashCode(conteudo);
    }

    @Override
    public String toString() {
        return "ExportacaoCsv[nomeDoArquivo=" + nomeDoArquivo + ", conteudo=" + Arrays.toString(conteudo) + "]";
    }
}
