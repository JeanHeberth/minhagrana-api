package com.br.minhagranaapi.shared.persistencia;

import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.FieldType;

/** Documento que pertence a um usuário (seção 5.2). Toda consulta filtra pelo usuarioId do token (RN05). */
public abstract class DocumentoComDono extends DocumentoComDatas {

    @Field(targetType = FieldType.OBJECT_ID)
    private String usuarioId;

    public String getUsuarioId() {
        return usuarioId;
    }

    public void setUsuarioId(String usuarioId) {
        this.usuarioId = usuarioId;
    }
}
