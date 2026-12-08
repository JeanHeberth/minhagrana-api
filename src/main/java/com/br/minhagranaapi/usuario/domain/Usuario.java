package com.br.minhagranaapi.usuario.domain;

import com.br.minhagranaapi.shared.persistencia.DocumentoComDatas;
import java.time.Instant;
import org.springframework.data.mongodb.core.mapping.Document;

/** Documento da coleção usuarios (seção 5.2). O e-mail é gravado em minúsculas (RN01). */
@Document("usuarios")
public class Usuario extends DocumentoComDatas {

    private String nome;
    private String email;
    private String senhaHash;
    private int tentativasLogin;
    private Instant bloqueadoAte;

    public String getNome() {
        return nome;
    }

    public void setNome(String nome) {
        this.nome = nome;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getSenhaHash() {
        return senhaHash;
    }

    public void setSenhaHash(String senhaHash) {
        this.senhaHash = senhaHash;
    }

    public int getTentativasLogin() {
        return tentativasLogin;
    }

    public void setTentativasLogin(int tentativasLogin) {
        this.tentativasLogin = tentativasLogin;
    }

    public Instant getBloqueadoAte() {
        return bloqueadoAte;
    }

    public void setBloqueadoAte(Instant bloqueadoAte) {
        this.bloqueadoAte = bloqueadoAte;
    }

    /** Nunca expõe o hash da senha em log ou depuração (RNF03). */
    @Override
    public String toString() {
        return "Usuario[id=" + getId() + "]";
    }
}
