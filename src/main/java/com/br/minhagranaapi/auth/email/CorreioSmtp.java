package com.br.minhagranaapi.auth.email;

import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

/** Envia o link de redefinição por SMTP (Spring Mail). Local e testes: Mailpit. */
public class CorreioSmtp implements CorreioDeRecuperacao {

    static final String ASSUNTO = "MinhaGrana: redefinição de senha";

    private final JavaMailSender smtp;
    private final String remetente;

    public CorreioSmtp(JavaMailSender smtp, String remetente) {
        this.smtp = smtp;
        this.remetente = remetente;
    }

    @Override
    public void enviarLink(String email, String nome, String link) {
        var mensagem = new SimpleMailMessage();
        mensagem.setFrom(remetente);
        mensagem.setTo(email);
        mensagem.setSubject(ASSUNTO);
        mensagem.setText("""
                Olá, %s.

                Recebemos um pedido para redefinir a senha da sua conta no MinhaGrana.
                Para criar uma nova senha, abra o link abaixo. Ele vale por 30 minutos e só pode ser usado uma vez.

                %s

                Se você não fez esse pedido, ignore este e-mail. Sua senha atual continua valendo.
                """.formatted(nome, link));
        smtp.send(mensagem);
    }
}
