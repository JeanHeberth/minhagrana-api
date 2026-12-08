package com.br.minhagranaapi.auth.service;

import com.br.minhagranaapi.shared.erro.ConflitoException;
import com.br.minhagranaapi.shared.erro.DadosInvalidosException;
import com.br.minhagranaapi.shared.seguranca.SenhaRn02;
import com.br.minhagranaapi.usuario.domain.Usuario;
import com.br.minhagranaapi.usuario.repository.UsuarioRepository;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/**
 * Cadastro de usuário (HU-04). E-mail único sem diferenciar maiúsculas e gravado em minúsculas
 * (RN01); a senha só é guardada como hash (RNF01). As categorias padrão (seção 5.4) são globais,
 * com usuarioId nulo, e ficam disponíveis para o novo usuário sem cópia.
 */
@Service
public class CadastroService {

    static final String EMAIL_JA_CADASTRADO = "E-mail já cadastrado";

    private final UsuarioRepository repositorio;
    private final PasswordEncoder codificador;
    private final Clock relogio;

    public CadastroService(UsuarioRepository repositorio, PasswordEncoder codificador, Clock relogio) {
        this.repositorio = repositorio;
        this.codificador = codificador;
        this.relogio = relogio;
    }

    public Usuario cadastrar(NovoUsuario novo) {
        var email = novo.email().strip().toLowerCase(Locale.ROOT);
        if (repositorio.existsByEmail(email)) {
            throw new ConflitoException(EMAIL_JA_CADASTRADO);
        }
        if (!SenhaRn02.aceitaPeloBCrypt(novo.senha())) {
            throw new DadosInvalidosException("A senha deve ter no máximo 72 bytes em UTF-8.");
        }
        var agora = relogio.instant().truncatedTo(ChronoUnit.MILLIS);
        var usuario = new Usuario();
        usuario.setNome(novo.nome().strip());
        usuario.setEmail(email);
        usuario.setSenhaHash(codificador.encode(novo.senha()));
        usuario.setTentativasLogin(0);
        usuario.setCriadoEm(agora);
        usuario.setAtualizadoEm(agora);
        try {
            return repositorio.insert(usuario);
        } catch (DuplicateKeyException corrida) {
            // Dois cadastros simultâneos: o índice único { email: 1 } barra o segundo.
            throw new ConflitoException(EMAIL_JA_CADASTRADO);
        }
    }
}
