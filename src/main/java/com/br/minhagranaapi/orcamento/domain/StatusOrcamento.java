package com.br.minhagranaapi.orcamento.domain;

import java.math.BigDecimal;

/** RN13: OK abaixo de 80%, ATENCAO de 80% até menos de 100%, ESTOURADO a partir de 100%. */
public enum StatusOrcamento {
    OK,
    ATENCAO,
    ESTOURADO;

    private static final BigDecimal LIMITE_DE_ATENCAO = BigDecimal.valueOf(80);
    private static final BigDecimal LIMITE_DE_ESTOURO = BigDecimal.valueOf(100);

    public static StatusOrcamento de(BigDecimal percentual) {
        if (percentual.compareTo(LIMITE_DE_ESTOURO) >= 0) {
            return ESTOURADO;
        }
        return percentual.compareTo(LIMITE_DE_ATENCAO) >= 0 ? ATENCAO : OK;
    }
}
