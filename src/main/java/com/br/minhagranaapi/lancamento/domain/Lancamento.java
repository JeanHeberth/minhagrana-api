package com.br.minhagranaapi.lancamento.domain;

import com.br.minhagranaapi.shared.persistencia.DocumentoComDono;
import java.math.BigDecimal;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.FieldType;

/**
 * Documento da coleção lancamentos (seção 5.2). Guarda contaId e categoriaId como referência, o valor em
 * Decimal128 (RN18) e a data como texto AAAA-MM-DD, para não mudar de dia por fuso.
 */
@Document("lancamentos")
public class Lancamento extends DocumentoComDono {

    @Field(targetType = FieldType.OBJECT_ID)
    private String contaId;
    @Field(targetType = FieldType.OBJECT_ID)
    private String categoriaId;
    @Field(targetType = FieldType.OBJECT_ID)
    private String transferenciaId;
    private Parcelamento parcelamento;
    private TipoLancamento tipo;
    private String descricao;
    @Field(targetType = FieldType.DECIMAL128)
    private BigDecimal valor;
    private String data;
    private boolean pago;
    private String observacao;

    public String getContaId() {
        return contaId;
    }

    public void setContaId(String contaId) {
        this.contaId = contaId;
    }

    public String getCategoriaId() {
        return categoriaId;
    }

    public void setCategoriaId(String categoriaId) {
        this.categoriaId = categoriaId;
    }

    /** Liga os dois lados de uma transferência (seção 5.2); nulo nos lançamentos comuns. */
    public String getTransferenciaId() {
        return transferenciaId;
    }

    public void setTransferenciaId(String transferenciaId) {
        this.transferenciaId = transferenciaId;
    }

    /** Agrupador lógico das parcelas de uma compra parcelada (seção 5.2); nulo no lançamento à vista. */
    public Parcelamento getParcelamento() {
        return parcelamento;
    }

    public void setParcelamento(Parcelamento parcelamento) {
        this.parcelamento = parcelamento;
    }

    public TipoLancamento getTipo() {
        return tipo;
    }

    public void setTipo(TipoLancamento tipo) {
        this.tipo = tipo;
    }

    public String getDescricao() {
        return descricao;
    }

    public void setDescricao(String descricao) {
        this.descricao = descricao;
    }

    public BigDecimal getValor() {
        return valor;
    }

    public void setValor(BigDecimal valor) {
        this.valor = valor;
    }

    public String getData() {
        return data;
    }

    public void setData(String data) {
        this.data = data;
    }

    public boolean isPago() {
        return pago;
    }

    public void setPago(boolean pago) {
        this.pago = pago;
    }

    public String getObservacao() {
        return observacao;
    }

    public void setObservacao(String observacao) {
        this.observacao = observacao;
    }

    @Override
    public String toString() {
        return "Lancamento[id=" + getId() + "]";
    }
}
