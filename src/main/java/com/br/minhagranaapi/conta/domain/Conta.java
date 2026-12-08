package com.br.minhagranaapi.conta.domain;

import com.br.minhagranaapi.shared.persistencia.DocumentoComDono;
import java.math.BigDecimal;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.FieldType;

/**
 * Documento da coleção contas (seção 5.2). O nome é único por usuário e o saldo inicial é gravado
 * como Decimal128. O saldo atual não é gravado: é calculado a partir dos lançamentos (RN04).
 */
@Document("contas")
public class Conta extends DocumentoComDono {

    private String nome;
    private TipoConta tipo;
    @Field(targetType = FieldType.DECIMAL128)
    private BigDecimal saldoInicial;
    private String cor;
    private boolean arquivada;

    public String getNome() {
        return nome;
    }

    public void setNome(String nome) {
        this.nome = nome;
    }

    public TipoConta getTipo() {
        return tipo;
    }

    public void setTipo(TipoConta tipo) {
        this.tipo = tipo;
    }

    public BigDecimal getSaldoInicial() {
        return saldoInicial;
    }

    public void setSaldoInicial(BigDecimal saldoInicial) {
        this.saldoInicial = saldoInicial;
    }

    public String getCor() {
        return cor;
    }

    public void setCor(String cor) {
        this.cor = cor;
    }

    public boolean isArquivada() {
        return arquivada;
    }

    public void setArquivada(boolean arquivada) {
        this.arquivada = arquivada;
    }

    @Override
    public String toString() {
        return "Conta[id=" + getId() + "]";
    }
}
