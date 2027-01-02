package com.br.minhagranaapi;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZonedDateTime;

/**
 * "Agora" dos testes de integração, usado pela API e pelos próprios testes. Corre como o relógio do sistema,
 * deslocado para uma referência: a propriedade {@code teste.agora} (instante ISO-8601) ou, sem ela, o próximo
 * meio-dia em America/Sao_Paulo. O padrão nunca atravessa uma virada de dia durante a suíte e não fica atrás do
 * relógio do MongoDB, cujo índice TTL apagaria documentos ainda válidos para a API.
 */
public final class RelogioDeReferencia {

    private static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");
    private static final Clock RELOGIO = Clock.offset(Clock.systemUTC(), Duration.between(Instant.now(), referencia()));

    private RelogioDeReferencia() {
    }

    public static Clock relogio() {
        return RELOGIO;
    }

    public static Instant agora() {
        return RELOGIO.instant();
    }

    /** Data de hoje em America/Sao_Paulo (RN14). */
    public static LocalDate hoje() {
        return LocalDate.now(RELOGIO.withZone(FUSO));
    }

    public static YearMonth mesAtual() {
        return YearMonth.from(hoje());
    }

    private static Instant referencia() {
        var informada = System.getProperty("teste.agora");
        if (informada != null) {
            return Instant.parse(informada);
        }
        var agora = ZonedDateTime.now(FUSO);
        var meioDia = agora.with(LocalTime.NOON);
        return (meioDia.isBefore(agora) ? meioDia.plusDays(1) : meioDia).toInstant();
    }
}
