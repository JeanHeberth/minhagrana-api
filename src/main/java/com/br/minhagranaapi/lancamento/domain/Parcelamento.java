package com.br.minhagranaapi.lancamento.domain;

import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.FieldType;

/**
 * Agrupador das parcelas de uma compra (seção 5.2: parcelamento { id, numero, total }, sem coleção própria). O campo
 * gravado é "id"; o componente se chama grupoId porque o Spring Data trata qualquer propriedade "id" como _id.
 */
public record Parcelamento(@Field(name = "id", targetType = FieldType.OBJECT_ID) String grupoId, int numero,
        int total) {
}
