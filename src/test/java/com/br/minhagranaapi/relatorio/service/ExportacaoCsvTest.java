package com.br.minhagranaapi.relatorio.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ExportacaoCsvTest {

    @Test
    void igualdadeConsideraOConteudoDoArray() {
        var a = new ExportacaoCsv("x.csv", new byte[] {1, 2, 3});
        var b = new ExportacaoCsv("x.csv", new byte[] {1, 2, 3});

        assertThat(a).isEqualTo(b).hasSameHashCodeAs(b);
    }

    @Test
    void conteudoOuNomeDiferentesTornamOsObjetosDiferentes() {
        var base = new ExportacaoCsv("x.csv", new byte[] {1, 2, 3});

        assertThat(base).isNotEqualTo(new ExportacaoCsv("x.csv", new byte[] {1, 2, 4}));
        assertThat(base).isNotEqualTo(new ExportacaoCsv("y.csv", new byte[] {1, 2, 3}));
    }

    @Test
    void toStringMostraOConteudoDoArray() {
        var a = new ExportacaoCsv("x.csv", new byte[] {1, 2, 3});

        assertThat(a.toString()).contains("x.csv").contains("[1, 2, 3]");
    }
}
