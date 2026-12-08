package com.br.minhagranaapi.auth.domain;

import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("tentativas_email_desconhecido")
public record TentativasDeEmailDesconhecido(@Id String id, int tentativas, Instant bloqueadoAte, Instant expiraEm) {
}
