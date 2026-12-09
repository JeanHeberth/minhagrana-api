package com.br.minhagranaapi.shared.validacao;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;

public class DataRn14Validator implements ConstraintValidator<DataRn14, LocalDate> {

    /** Fuso do "hoje" da API, o mesmo do mês atual no contrato (parâmetro Mes). */
    private static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");
    private static final LocalDate INICIO = LocalDate.of(2000, 1, 1);

    private final Clock relogio;

    public DataRn14Validator(Clock relogio) {
        this.relogio = relogio;
    }

    @Override
    public boolean isValid(LocalDate data, ConstraintValidatorContext contexto) {
        return data == null || dentroDoLimite(data, relogio);
    }

    /** Usado também pelo parcelamento, que confere a data de cada parcela (MG-73). */
    public static boolean dentroDoLimite(LocalDate data, Clock relogio) {
        var hoje = LocalDate.now(relogio.withZone(FUSO));
        return !data.isBefore(INICIO) && !data.isAfter(hoje.plusYears(5));
    }
}
