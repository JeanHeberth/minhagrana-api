package com.br.minhagranaapi;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Teste quebrado de propósito para validar que o CI bloqueia o merge (MG-32 / TS-002). Não integrar. */
class Mg32TesteQuebradoTest {

    @Test
    @DisplayName("MG-32 / TS-002 teste quebrado de propósito")
    void falhaDePropósito() {
        assertEquals(1, 2, "falha intencional do MG-32 para provar o bloqueio do PR");
    }
}
