package com.br.minhagranaapi.auth.service;

import com.br.minhagranaapi.auth.domain.TokenRecuperacao;
import com.br.minhagranaapi.auth.email.CorreioDeRecuperacao;
import com.br.minhagranaapi.auth.repository.RecuperacaoSenhaRepository;
import com.br.minhagranaapi.shared.erro.LinkInvalidoException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.regex.Pattern;
import org.bson.types.ObjectId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Recuperação de senha (HU-06, RN15). O pedido nunca revela se o e-mail existe; o token é aleatório,
 * de uso único, vale 30 minutos e só o hash SHA-256 fica no banco. Redefinir revoga todas as sessões (RN17).
 */
@Service
public class RecuperacaoSenhaService {

    static final Duration VALIDADE = Duration.ofMinutes(30);
    private static final Pattern FORMATO_DO_TOKEN = Pattern.compile("[A-Za-z0-9_-]{43}");
    private static final Logger log = LoggerFactory.getLogger(RecuperacaoSenhaService.class);

    private final RecuperacaoSenhaRepository repositorio;
    private final CorreioDeRecuperacao correio;
    private final PasswordEncoder senhas;
    private final Clock relogio;
    private final TransactionTemplate transacao;
    private final String linkBase;
    private final SecureRandom aleatorio = new SecureRandom();

    public RecuperacaoSenhaService(RecuperacaoSenhaRepository repositorio, CorreioDeRecuperacao correio,
            PasswordEncoder senhas, Clock relogio, PlatformTransactionManager transacoes,
            @Value("${minhagrana.auth.recuperacao.link-base}") String linkBase) {
        this.repositorio = repositorio;
        this.correio = correio;
        this.senhas = senhas;
        this.relogio = relogio;
        this.transacao = new TransactionTemplate(transacoes);
        this.linkBase = linkBase;
    }

    public void solicitar(String email) {
        var usuario = repositorio.buscarUsuario(email.strip().toLowerCase(Locale.ROOT));
        if (usuario == null) {
            return;
        }
        var bytes = new byte[32];
        aleatorio.nextBytes(bytes);
        var token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        var agora = agora();
        var usuarioId = new ObjectId(usuario.getId());
        repositorio.inserir(new TokenRecuperacao(null, usuarioId, hash(token), agora.plus(VALIDADE), null, agora));
        try {
            correio.enviarLink(usuario.getEmail(), usuario.getNome(), linkBase + token);
        } catch (RuntimeException falha) {
            // O cliente recebe 202 de qualquer forma; o log não leva e-mail nem token (RNF03).
            log.error("Falha ao enviar e-mail de recuperação para o usuário {}", usuarioId, falha);
        }
    }

    public void redefinir(String token, String novaSenha) {
        if (token == null || !FORMATO_DO_TOKEN.matcher(token).matches()) {
            throw new LinkInvalidoException();
        }
        var tokenHash = hash(token);
        var novoHash = senhas.encode(novaSenha);
        var redefinida = transacao.execute(status -> {
            var agora = agora();
            var consumido = repositorio.consumir(tokenHash, agora);
            if (consumido == null) {
                return false;
            }
            repositorio.trocarSenha(consumido.usuarioId(), novoHash, agora);
            repositorio.revogarSessoesETokens(consumido.usuarioId(), agora);
            return true;
        });
        if (!Boolean.TRUE.equals(redefinida)) {
            throw new LinkInvalidoException();
        }
    }

    private Instant agora() {
        return relogio.instant().truncatedTo(ChronoUnit.MILLIS);
    }

    private static String hash(String token) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 indisponível.", ex);
        }
    }
}
