package com.br.minhagranaapi.usuario.service;

import com.br.minhagranaapi.shared.erro.CredencialInvalidaException;
import com.br.minhagranaapi.shared.erro.DadosInvalidosException;
import com.br.minhagranaapi.shared.persistencia.TransacoesMongo;
import com.br.minhagranaapi.shared.seguranca.SenhaRn02;
import com.br.minhagranaapi.usuario.domain.Usuario;
import com.br.minhagranaapi.usuario.repository.PerfilRepository;
import com.br.minhagranaapi.usuario.repository.UsuarioRepository;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class PerfilService {

    private final UsuarioRepository usuarios;
    private final PerfilRepository perfis;
    private final PasswordEncoder senhas;
    private final TransacoesMongo transacoes;
    private final Clock relogio;

    public PerfilService(UsuarioRepository usuarios, PerfilRepository perfis, PasswordEncoder senhas,
            TransacoesMongo transacoes, Clock relogio) {
        this.usuarios = usuarios;
        this.perfis = perfis;
        this.senhas = senhas;
        this.transacoes = transacoes;
        this.relogio = relogio;
    }

    public Usuario consultar(String id) {
        return usuarios.findById(id).orElseThrow(CredencialInvalidaException::new);
    }

    public Usuario alterarNome(String id, String nome) {
        var nomeNormalizado = nome.strip();
        if (nomeNormalizado.length() < 2) {
            throw new DadosInvalidosException("O nome deve ter pelo menos 2 caracteres.");
        }
        var atualizado = perfis.alterarNome(id, nomeNormalizado, relogio.instant().truncatedTo(ChronoUnit.MILLIS));
        if (atualizado == null) {
            throw new CredencialInvalidaException();
        }
        return atualizado;
    }

    public void trocarSenha(String id, String senhaAtual, String novaSenha) {
        var usuario = consultar(id);
        conferirSenha(usuario, senhaAtual);
        if (!SenhaRn02.aceitaPeloBCrypt(novaSenha)) {
            throw new DadosInvalidosException("A nova senha deve ter no máximo 72 bytes em UTF-8.");
        }
        var agora = relogio.instant().truncatedTo(ChronoUnit.MILLIS);
        if (!perfis.trocarSenha(usuario, senhas.encode(novaSenha), agora)) {
            consultar(id);
            throw senhaAtualIncorreta();
        }
    }

    public void excluir(String id, String senha) {
        var usuario = consultar(id);
        conferirSenha(usuario, senha);
        if (!transacoes.executar(() -> perfis.removerConta(usuario))) {
            consultar(id);
            throw senhaAtualIncorreta();
        }
    }

    private void conferirSenha(Usuario usuario, String senha) {
        if (!SenhaRn02.aceitaPeloBCrypt(senha) || !senhas.matches(senha, usuario.getSenhaHash())) {
            throw senhaAtualIncorreta();
        }
    }

    private static DadosInvalidosException senhaAtualIncorreta() {
        return new DadosInvalidosException("Senha atual incorreta.");
    }
}
