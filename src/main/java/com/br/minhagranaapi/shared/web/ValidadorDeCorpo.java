package com.br.minhagranaapi.shared.web;

import com.br.minhagranaapi.shared.erro.CamposInvalidosException;
import com.br.minhagranaapi.shared.erro.CamposInvalidosException.CampoInvalido;
import jakarta.validation.Validator;
import java.util.Comparator;
import org.springframework.stereotype.Component;

/**
 * Valida o corpo depois de conferir o dono do recurso, na ordem do contrato (401, 404, 403, 400, 409).
 * Responde 400 com a mesma lista {@code erros[campo, mensagem]} da validação do Spring.
 */
@Component
public class ValidadorDeCorpo {

    private final Validator validador;

    public ValidadorDeCorpo(Validator validador) {
        this.validador = validador;
    }

    public void validar(Object corpo) {
        var erros = validador.validate(corpo).stream()
                .map(violacao -> new CampoInvalido(violacao.getPropertyPath().toString(), violacao.getMessage()))
                .sorted(Comparator.comparing(CampoInvalido::campo))
                .toList();
        if (!erros.isEmpty()) {
            throw new CamposInvalidosException(erros);
        }
    }
}
