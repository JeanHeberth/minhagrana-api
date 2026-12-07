package com.br.minhagranaapi.shared.config;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/** Hash de senha com BCrypt custo 12 (RNF01) e relógio UTC injetável nos serviços. */
@Configuration(proxyBeanMethods = false)
public class SegurancaConfig {

    static final int CUSTO_BCRYPT = 12;

    @Bean
    PasswordEncoder codificadorDeSenha() {
        return new BCryptPasswordEncoder(CUSTO_BCRYPT);
    }

    @Bean
    Clock relogio() {
        return Clock.systemUTC();
    }
}
