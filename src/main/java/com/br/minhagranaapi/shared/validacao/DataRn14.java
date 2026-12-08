package com.br.minhagranaapi.shared.validacao;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** RN14: data do lançamento entre 01/01/2000 e hoje + 5 anos (America/Sao_Paulo), limites inclusos. Nulo é válido. */
@Target({ElementType.FIELD, ElementType.RECORD_COMPONENT, ElementType.PARAMETER, ElementType.ANNOTATION_TYPE})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = DataRn14Validator.class)
public @interface DataRn14 {

    String message() default "deve estar entre 2000-01-01 e hoje + 5 anos";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
