package com.br.minhagranaapi.auth.email;

import org.springframework.mail.javamail.JavaMailSender;

public class CorreioSmtp implements CorreioDeRecuperacao {

    public CorreioSmtp(JavaMailSender smtp, String remetente) {
    }

    @Override
    public void enviarLink(String email, String nome, String link) {
    }
}
