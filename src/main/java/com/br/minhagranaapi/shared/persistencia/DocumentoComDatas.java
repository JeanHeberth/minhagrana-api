package com.br.minhagranaapi.shared.persistencia;

import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.FieldType;

/** Campos comuns dos documentos (seção 5.2): id como ObjectId e as datas de criação e atualização em UTC. */
public abstract class DocumentoComDatas {

    @Id
    @Field(targetType = FieldType.OBJECT_ID)
    private String id;
    private Instant criadoEm;
    private Instant atualizadoEm;

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public Instant getCriadoEm() {
        return criadoEm;
    }

    public void setCriadoEm(Instant criadoEm) {
        this.criadoEm = criadoEm;
    }

    public Instant getAtualizadoEm() {
        return atualizadoEm;
    }

    public void setAtualizadoEm(Instant atualizadoEm) {
        this.atualizadoEm = atualizadoEm;
    }
}
