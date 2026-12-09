package com.br.minhagranaapi.lancamento.api;

import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;

/** Rejeita coerções no número de parcelas e distingue campo ausente de null explícito. */
final class ParcelasDeserializer extends ValueDeserializer<Integer> {

    @Override
    public Integer deserialize(JsonParser parser, DeserializationContext contexto) {
        if (parser.hasToken(JsonToken.VALUE_NUMBER_INT)) {
            return parser.getIntValue();
        }
        return contexto.reportInputMismatch(Integer.class, "parcelas deve ser um número inteiro");
    }

    @Override
    public Integer getNullValue(DeserializationContext contexto) {
        return contexto.reportInputMismatch(Integer.class, "parcelas deve ser um número inteiro");
    }

    @Override
    public Integer getAbsentValue(DeserializationContext contexto) {
        return null;
    }
}
