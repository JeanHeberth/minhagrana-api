package com.br.minhagranaapi.shared.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.br.minhagranaapi.usuario.repository.UsuarioRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;

class JwtConfigTest {

    private final JwtConfig configuracao = new JwtConfig();

    @Test
    void chaveConfiguradaPermiteVerificarJwtEmitidoPorOutraInstancia() throws Exception {
        var chavesDaPrimeiraInstancia = configuracao.chavesJwt("");
        var chavePrivada = Base64.getEncoder().encodeToString(chavesDaPrimeiraInstancia.getPrivate().getEncoded());
        var chavesDaSegundaInstancia = configuracao.chavesJwt(chavePrivada);
        var relogio = Clock.fixed(Instant.parse("2026-12-07T15:00:00Z"), ZoneOffset.UTC);
        var usuarioId = new ObjectId().toHexString();
        var usuarios = mock(UsuarioRepository.class);
        when(usuarios.existsById(usuarioId)).thenReturn(true);
        var jwt = configuracao.codificadorJwt(chavesDaPrimeiraInstancia)
                .encode(JwtEncoderParameters.from(JwsHeader.with(SignatureAlgorithm.RS256).build(),
                        JwtClaimsSet.builder().issuer(JwtConfig.EMISSOR).subject(usuarioId)
                                .expiresAt(relogio.instant().plus(Duration.ofMinutes(15))).build()));
        var decodificador = configuracao.decodificadorJwt(chavesDaSegundaInstancia, relogio, usuarios);

        assertThat(decodificador.decode(jwt.getTokenValue()).getSubject()).isEqualTo(usuarioId);
        var decodificadorComOutraChave = configuracao.decodificadorJwt(configuracao.chavesJwt(""), relogio, usuarios);
        assertThatThrownBy(() -> decodificadorComOutraChave.decode(jwt.getTokenValue()))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void chaveInvalidaDaErroDeConfiguracaoSemExporOValor() {
        assertThatThrownBy(() -> configuracao.chavesJwt("formato-invalido"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("PKCS#8")
                .hasMessageNotContaining("formato-invalido");
    }
}
