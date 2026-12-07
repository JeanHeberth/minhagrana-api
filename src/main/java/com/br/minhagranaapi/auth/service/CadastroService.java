package com.br.minhagranaapi.auth.service;

import com.br.minhagranaapi.usuario.domain.Usuario;
import com.br.minhagranaapi.usuario.repository.UsuarioRepository;
import java.time.Clock;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class CadastroService {

    public CadastroService(UsuarioRepository repositorio, PasswordEncoder codificador, Clock relogio) {
    }

    public Usuario cadastrar(NovoUsuario novo) {
        throw new UnsupportedOperationException("ainda não implementado");
    }
}
