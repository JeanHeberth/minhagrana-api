package com.br.minhagranaapi.shared.validacao;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.time.Clock;
import java.time.LocalDate;

public class DataRn14Validator implements ConstraintValidator<DataRn14, LocalDate> {

    private final Clock relogio;

    public DataRn14Validator(Clock relogio) {
        this.relogio = relogio;
    }

    @Override
    public boolean isValid(LocalDate data, ConstraintValidatorContext contexto) {
        throw new UnsupportedOperationException("MG-57: a implementar");
    }
}
