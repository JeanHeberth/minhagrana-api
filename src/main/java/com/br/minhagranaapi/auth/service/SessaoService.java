package com.br.minhagranaapi.auth.service;

import com.br.minhagranaapi.auth.domain.RefreshToken;
import com.br.minhagranaapi.auth.domain.TentativasDeEmailDesconhecido;
import com.br.minhagranaapi.auth.repository.SessaoRepository;
import com.br.minhagranaapi.shared.config.JwtConfig;
import com.br.minhagranaapi.shared.erro.CredencialInvalidaException;
import com.br.minhagranaapi.shared.erro.LoginBloqueadoException;
import com.br.minhagranaapi.shared.persistencia.TransacoesMongo;
import com.br.minhagranaapi.shared.seguranca.HashSha256;
import com.br.minhagranaapi.shared.seguranca.SenhaRn02;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.Locale;
import java.util.UUID;
import org.bson.types.ObjectId;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

@Service
public class SessaoService {

    public static final Duration VALIDADE_REFRESH = Duration.ofDays(7);
    static final Duration VALIDADE_ACCESS = Duration.ofMinutes(15);
    static final Duration DURACAO_BLOQUEIO = Duration.ofMinutes(15);
    private static final int LIMITE_TENTATIVAS = 5;

    private final SessaoRepository sessoes;
    private final PasswordEncoder senhas;
    private final Clock relogio;
    private final JwtEncoder jwt;
    private final TransacoesMongo transacoes;
    private final SecureRandom aleatorio = new SecureRandom();
    private final String hashParaUsuarioDesconhecido;

    public SessaoService(SessaoRepository sessoes, PasswordEncoder senhas, Clock relogio, JwtEncoder jwt,
            TransacoesMongo transacoes) {
        this.sessoes = sessoes;
        this.senhas = senhas;
        this.relogio = relogio;
        this.jwt = jwt;
        this.transacoes = transacoes;
        this.hashParaUsuarioDesconhecido = senhas.encode(UUID.randomUUID().toString());
    }

    public TokensDaSessao entrar(String email, String senha) {
        var emailNormalizado = email.strip().toLowerCase(Locale.ROOT);
        while (true) {
            var usuario = sessoes.buscarUsuario(emailNormalizado);
            if (usuario == null) {
                registrarErroDeEmailDesconhecido(emailNormalizado, senha);
                throw new CredencialInvalidaException();
            }
            var agora = agora();
            var bloqueio = usuario.getBloqueadoAte();
            verificarBloqueio(bloqueio, agora);

            boolean senhaValida = conferirSenha(senha, usuario.getSenhaHash());
            agora = agora();
            int errosAnteriores = bloqueio == null ? usuario.getTentativasLogin() : 0;
            int tentativas = senhaValida ? 0 : errosAnteriores + 1;
            var novoBloqueio = tentativas >= LIMITE_TENTATIVAS ? agora.plus(DURACAO_BLOQUEIO) : null;
            if (!sessoes.registrarTentativa(usuario, tentativas, novoBloqueio, agora)) {
                continue;
            }

            if (!senhaValida) {
                throw new CredencialInvalidaException();
            }
            var usuarioId = new ObjectId(usuario.getId());
            return transacoes.executar(() -> {
                if (!sessoes.serializarSessoes(usuarioId)) {
                    throw new CredencialInvalidaException();
                }
                return emitir(usuarioId, new ObjectId(), agora());
            });
        }
    }

    private void registrarErroDeEmailDesconhecido(String email, String senha) {
        var id = HashSha256.calcular(email);
        var anterior = sessoes.buscarTentativasDeEmailDesconhecido(id);
        verificarBloqueio(anterior == null ? null : anterior.bloqueadoAte(), agora());
        conferirSenha(senha, hashParaUsuarioDesconhecido);
        do {
            var agora = agora();
            verificarBloqueio(anterior == null ? null : anterior.bloqueadoAte(), agora);
            boolean expirada = anterior == null || !anterior.expiraEm().isAfter(agora);
            int tentativas = expirada ? 1 : anterior.tentativas() + 1;
            var expiraEm = agora.plus(DURACAO_BLOQUEIO);
            var bloqueadoAte = tentativas >= LIMITE_TENTATIVAS ? expiraEm : null;
            var novo = new TentativasDeEmailDesconhecido(id, tentativas, bloqueadoAte, expiraEm);
            if (sessoes.registrarTentativaDeEmailDesconhecido(anterior, novo)) {
                return;
            }
            anterior = sessoes.buscarTentativasDeEmailDesconhecido(id);
        } while (true);
    }

    private static void verificarBloqueio(Instant bloqueio, Instant agora) {
        if (bloqueio != null && bloqueio.isAfter(agora)) {
            long milissegundos = Duration.between(agora, bloqueio).toMillis();
            throw new LoginBloqueadoException((milissegundos + 999) / 1000);
        }
    }

    public TokensDaSessao renovar(String refreshToken) {
        var hash = hashDoRefresh(refreshToken);
        var resposta = transacoes.executar(() -> {
            var token = sessoes.buscarToken(hash);
            var agora = agora();
            if (tokenInvalido(token, agora) || !sessoes.serializarSessoes(token.usuarioId())) {
                return null;
            }
            if (token.substituidoPor() != null) {
                sessoes.revogarTodos(token.usuarioId(), agora);
                return null;
            }
            if (token.revogadoEm() != null) {
                return null;
            }
            var substitutoId = new ObjectId();
            sessoes.revogar(token, agora, substitutoId);
            return emitir(token.usuarioId(), substitutoId, agora);
        });
        // O 401 é produzido depois do commit para preservar a revogação em caso de reuso.
        if (resposta == null) {
            throw new CredencialInvalidaException();
        }
        return resposta;
    }

    /**
     * Encerra todas as sessões do usuário e abre uma nova. Deve rodar dentro da transação que troca a senha,
     * para a revogação e a emissão valerem juntas ou não valerem.
     */
    public TokensDaSessao reiniciarSessoes(ObjectId usuarioId) {
        var agora = agora();
        sessoes.revogarTodos(usuarioId, agora);
        return emitir(usuarioId, new ObjectId(), agora);
    }

    public void sair(String refreshToken) {
        var hash = hashDoRefresh(refreshToken);
        var revogado = transacoes.executar(() -> {
            var token = sessoes.buscarToken(hash);
            var agora = agora();
            if (tokenInvalido(token, agora) || token.revogadoEm() != null
                    || !sessoes.serializarSessoes(token.usuarioId())) {
                return false;
            }
            sessoes.revogar(token, agora, null);
            return true;
        });
        if (Boolean.FALSE.equals(revogado)) {
            throw new CredencialInvalidaException();
        }
    }

    private boolean conferirSenha(String senha, String hash) {
        // BCrypt usa no máximo 72 bytes. Recuse senhas maiores antes de comparar.
        return SenhaRn02.aceitaPeloBCrypt(senha) && senhas.matches(senha, hash);
    }

    private TokensDaSessao emitir(ObjectId usuarioId, ObjectId tokenId, Instant agora) {
        var claims = JwtClaimsSet.builder().issuer(JwtConfig.EMISSOR).subject(usuarioId.toHexString())
                .id(UUID.randomUUID().toString()).issuedAt(agora).expiresAt(agora.plus(VALIDADE_ACCESS)).build();
        var access = jwt.encode(JwtEncoderParameters.from(JwsHeader.with(SignatureAlgorithm.RS256).build(), claims));
        var bytes = new byte[32];
        aleatorio.nextBytes(bytes);
        var refresh = "rt_" + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        sessoes.inserir(new RefreshToken(tokenId, usuarioId, hashDoRefresh(refresh), agora.plus(VALIDADE_REFRESH),
                null, null));
        return new TokensDaSessao(access.getTokenValue(), refresh, VALIDADE_ACCESS.toSeconds());
    }

    private static boolean tokenInvalido(RefreshToken token, Instant agora) {
        return token == null || !token.expiraEm().isAfter(agora);
    }

    private static String hashDoRefresh(String token) {
        if (token == null || token.length() != 46 || !token.startsWith("rt_")) {
            throw new CredencialInvalidaException();
        }
        return HashSha256.calcular(token);
    }

    private Instant agora() {
        return relogio.instant().truncatedTo(ChronoUnit.MILLIS);
    }
}
