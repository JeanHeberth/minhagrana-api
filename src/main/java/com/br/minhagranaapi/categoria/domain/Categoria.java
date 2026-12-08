package com.br.minhagranaapi.categoria.domain;

import com.br.minhagranaapi.shared.persistencia.DocumentoComDono;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * Documento da coleção categorias (seção 5.2). Sem usuarioId é categoria padrão (seção 5.4), visível para
 * todos e protegida contra edição e exclusão (RN08). O nome é único por usuário e tipo.
 */
@Document("categorias")
public class Categoria extends DocumentoComDono {

    private String nome;
    private TipoCategoria tipo;
    private String icone;
    private String cor;
    private boolean ativa;

    public boolean isPadrao() {
        return getUsuarioId() == null;
    }

    public String getNome() {
        return nome;
    }

    public void setNome(String nome) {
        this.nome = nome;
    }

    public TipoCategoria getTipo() {
        return tipo;
    }

    public void setTipo(TipoCategoria tipo) {
        this.tipo = tipo;
    }

    public String getIcone() {
        return icone;
    }

    public void setIcone(String icone) {
        this.icone = icone;
    }

    public String getCor() {
        return cor;
    }

    public void setCor(String cor) {
        this.cor = cor;
    }

    public boolean isAtiva() {
        return ativa;
    }

    public void setAtiva(boolean ativa) {
        this.ativa = ativa;
    }

    @Override
    public String toString() {
        return "Categoria[id=" + getId() + "]";
    }
}
