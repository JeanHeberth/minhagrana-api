package com.br.minhagranaapi.shared.config;

import com.br.minhagranaapi.auth.email.CorreioDeRecuperacao;
import com.br.minhagranaapi.auth.email.CorreioSmtp;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mail.javamail.JavaMailSender;

/** E-mail via SMTP (Spring Mail). No ambiente local vai para o Mailpit do docker compose. */
@Configuration(proxyBeanMethods = false)
public class CorreioConfig {

    @Bean
    CorreioDeRecuperacao correioDeRecuperacao(JavaMailSender smtp,
            @Value("${minhagrana.mail.remetente}") String remetente) {
        return new CorreioSmtp(smtp, remetente);
    }
}
