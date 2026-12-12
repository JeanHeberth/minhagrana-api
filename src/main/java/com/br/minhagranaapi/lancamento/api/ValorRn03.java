package com.br.minhagranaapi.lancamento.api;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** RN03: valor obrigatório, maior que zero, no máximo 2 casas e até 999.999.999,99. */
@NotNull(message = "é obrigatório")
@DecimalMin(value = "0", inclusive = false, message = "deve ser maior que zero")
@Digits(integer = 9, fraction = 2, message = "deve ter no máximo 2 casas decimais e ser até 999.999.999,99")
@Target({ElementType.FIELD, ElementType.RECORD_COMPONENT, ElementType.PARAMETER})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = {})
public @interface ValorRn03 {

    String message() default "";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
