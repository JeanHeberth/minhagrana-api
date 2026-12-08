package com.br.minhagranaapi.auth.service;

import com.br.minhagranaapi.auth.email.CorreioDeRecuperacao;
import com.br.minhagranaapi.auth.repository.RecuperacaoSenhaRepository;
import java.time.Clock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;

@Service
public class RecuperacaoSenhaService {

    public RecuperacaoSenhaService(RecuperacaoSenhaRepository repositorio, CorreioDeRecuperacao correio,
            PasswordEncoder senhas, Clock relogio, PlatformTransactionManager transacoes,
            @Value("${minhagrana.auth.recuperacao.link-base}") String linkBase) {
    }

    public void solicitar(String email) {
        throw new UnsupportedOperationException("ainda não implementado");
    }

    public void redefinir(String token, String novaSenha) {
        throw new UnsupportedOperationException("ainda não implementado");
    }
}
