package com.br.minhagranaapi.lancamento.domain;

import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.FieldType;

/** Schema Parcelamento do contrato: grupo (ObjectId gerado, sem coleção própria), número e total de parcelas. */
public record Parcelamento(@Field(targetType = FieldType.OBJECT_ID) String id, int numero, int total) {
}
