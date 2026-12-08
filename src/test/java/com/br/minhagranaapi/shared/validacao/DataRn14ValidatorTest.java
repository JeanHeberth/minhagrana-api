package com.br.minhagranaapi.shared.validacao;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

/** RN14: data entre 01/01/2000 e hoje + 5 anos, com "hoje" no fuso America/Sao_Paulo. */
class DataRn14ValidatorTest {

    /** 02:30 UTC de 10/12/2026 ainda é 09/12/2026 em São Paulo (UTC-3). */
    private final DataRn14Validator validador =
            new DataRn14Validator(Clock.fixed(Instant.parse("2026-12-10T02:30:00Z"), ZoneOffset.UTC));

    @Test
    void aceitaOsLimitesExatos() {
        assertThat(validador.isValid(LocalDate.of(2000, 1, 1), null)).isTrue();
        assertThat(validador.isValid(LocalDate.of(2031, 12, 9), null)).isTrue();
    }

    @Test
    void recusaForaDosLimites() {
        assertThat(validador.isValid(LocalDate.of(1999, 12, 31), null)).isFalse();
        assertThat(validador.isValid(LocalDate.of(2031, 12, 10), null)).isFalse();
    }

    @Test
    void nuloFicaParaONotNull() {
        assertThat(validador.isValid(null, null)).isTrue();
    }
}
