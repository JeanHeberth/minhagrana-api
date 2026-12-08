package com.br.minhagranaapi.auth.domain;

import java.time.Instant;
import org.bson.types.ObjectId;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/** Coleção tokens_recuperacao (seção 5.2): só o hash do token, uso único e TTL em expiraEm (RN15). */
@Document("tokens_recuperacao")
public record TokenRecuperacao(@Id ObjectId id, ObjectId usuarioId, String tokenHash, Instant expiraEm,
        Instant usadoEm, Instant criadoEm) {

    @Override
    public String toString() {
        return "TokenRecuperacao[id=" + id + "]";
    }
}
