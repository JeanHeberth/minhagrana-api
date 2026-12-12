package com.br.minhagranaapi.orcamento.domain;

import com.br.minhagranaapi.shared.persistencia.DocumentoComDono;
import java.math.BigDecimal;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.FieldType;

/**
 * Documento da coleção orcamentos (seção 5.2): limite mensal de uma categoria de despesa. O mês é texto AAAA-MM e
 * o limite é Decimal128 (RN18). Há um único orçamento por usuário, categoria e mês (RN12).
 */
@Document("orcamentos")
public class Orcamento extends DocumentoComDono {

    @Field(targetType = FieldType.OBJECT_ID)
    private String categoriaId;
    private String mes;
    @Field(targetType = FieldType.DECIMAL128)
    private BigDecimal valorLimite;

    public String getCategoriaId() {
        return categoriaId;
    }

    public void setCategoriaId(String categoriaId) {
        this.categoriaId = categoriaId;
    }

    public String getMes() {
        return mes;
    }

    public void setMes(String mes) {
        this.mes = mes;
    }

    public BigDecimal getValorLimite() {
        return valorLimite;
    }

    public void setValorLimite(BigDecimal valorLimite) {
        this.valorLimite = valorLimite;
    }

    @Override
    public String toString() {
        return "Orcamento[id=" + getId() + "]";
    }
}
