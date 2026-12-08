package com.br.minhagranaapi.auth.email;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

/** O e-mail de recuperação leva o link e avisa a validade de 30 minutos (RN15). */
class CorreioSmtpTest {

    private final JavaMailSender smtp = mock(JavaMailSender.class);
    private final CorreioSmtp correio = new CorreioSmtp(smtp, "nao-responda@minhagrana.test");

    @Test
    void enviaOLinkParaODestinatario() {
        correio.enviarLink("ana@exemplo.com", "Ana", "http://localhost:4200/redefinir-senha?token=abc");

        var mensagem = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(smtp).send(mensagem.capture());
        assertThat(mensagem.getValue().getTo()).containsExactly("ana@exemplo.com");
        assertThat(mensagem.getValue().getFrom()).isEqualTo("nao-responda@minhagrana.test");
        assertThat(mensagem.getValue().getSubject()).isEqualTo("MinhaGrana: redefinição de senha");
        assertThat(mensagem.getValue().getText())
                .contains("Olá, Ana")
                .contains("http://localhost:4200/redefinir-senha?token=abc")
                .contains("30 minutos");
    }
}
