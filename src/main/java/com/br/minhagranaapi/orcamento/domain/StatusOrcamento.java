package com.br.minhagranaapi.orcamento.domain;

import java.math.BigDecimal;

/** RN13: OK abaixo de 80%, ATENCAO de 80% até menos de 100%, ESTOURADO a partir de 100%. */
public enum StatusOrcamento {
    OK,
    ATENCAO,
    ESTOURADO;

    public static StatusOrcamento de(BigDecimal percentual) {
        throw new UnsupportedOperationException();
    }
}
