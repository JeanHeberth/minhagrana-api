package com.br.minhagranaapi.shared.erro;

import java.util.List;

/**
 * Campos inválidos detectados depois de conferir o dono do recurso, para respeitar a ordem do contrato
 * (401, 404, 400). Responde 400 com a mesma lista {@code erros[campo, mensagem]} da validação do Spring.
 */
public class CamposInvalidosException extends MinhaGranaException {

    public record CampoInvalido(String campo, String mensagem) {
    }

    private final transient List<CampoInvalido> erros;

    public CamposInvalidosException(List<CampoInvalido> erros) {
        super(TipoDeErro.DADOS_INVALIDOS, "Um ou mais campos estão inválidos.");
        this.erros = List.copyOf(erros);
    }

    public List<CampoInvalido> erros() {
        return erros;
    }
}
