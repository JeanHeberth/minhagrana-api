package com.br.minhagranaapi.auth.domain;

import java.time.Instant;
import org.bson.types.ObjectId;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("refresh_tokens")
public record RefreshToken(@Id ObjectId id, ObjectId usuarioId, String tokenHash, Instant expiraEm,
        Instant revogadoEm, ObjectId substituidoPor) {

    @Override
    public String toString() {
        return "RefreshToken[id=" + id + "]";
    }
}
