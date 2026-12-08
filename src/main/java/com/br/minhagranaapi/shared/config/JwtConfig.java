package com.br.minhagranaapi.shared.config;

import com.br.minhagranaapi.usuario.repository.UsuarioRepository;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.RSAPublicKeySpec;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import org.bson.types.ObjectId;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

@Configuration(proxyBeanMethods = false)
public class JwtConfig {

    public static final String EMISSOR = "minhagrana-api";

    @Bean
    KeyPair chavesJwt(@Value("${minhagrana.auth.chave-rsa-privada}") String chaveBase64)
            throws GeneralSecurityException {
        if (chaveBase64.isBlank()) {
            var gerador = KeyPairGenerator.getInstance("RSA");
            gerador.initialize(2048);
            return gerador.generateKeyPair();
        }

        var fabrica = KeyFactory.getInstance("RSA");
        try {
            var der = Base64.getDecoder().decode(chaveBase64.strip());
            var privada = (RSAPrivateCrtKey) fabrica.generatePrivate(new PKCS8EncodedKeySpec(der));
            if (privada.getModulus().bitLength() < 2048) {
                throw new IllegalStateException("A chave RSA do JWT deve ter pelo menos 2048 bits.");
            }
            var publica = fabrica.generatePublic(new RSAPublicKeySpec(privada.getModulus(), privada.getPublicExponent()));
            return new KeyPair(publica, privada);
        } catch (IllegalArgumentException | GeneralSecurityException | ClassCastException ex) {
            throw new IllegalStateException("Configure a chave RSA do JWT em PKCS#8 DER codificada em Base64.");
        }
    }

    @Bean
    NimbusJwtEncoder codificadorJwt(KeyPair chavesJwt) {
        var chave = new RSAKey.Builder((RSAPublicKey) chavesJwt.getPublic())
                .privateKey(chavesJwt.getPrivate()).build();
        return new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(chave)));
    }

    @Bean
    NimbusJwtDecoder decodificadorJwt(KeyPair chavesJwt, Clock relogio, UsuarioRepository usuarios) {
        var decoder = NimbusJwtDecoder.withPublicKey((RSAPublicKey) chavesJwt.getPublic())
                .signatureAlgorithm(SignatureAlgorithm.RS256).build();
        var validade = new JwtTimestampValidator(Duration.ZERO);
        validade.setClock(relogio);
        var expiracao = new JwtClaimValidator<Instant>("exp",
                exp -> exp != null && exp.isAfter(relogio.instant()));
        var validadoresDoJwt = new DelegatingOAuth2TokenValidator<>(expiracao, validade, new JwtIssuerValidator(EMISSOR));
        var contaAtiva = new JwtClaimValidator<String>("sub",
                id -> id != null && ObjectId.isValid(id) && usuarios.existsById(id));
        decoder.setJwtValidator(jwt -> {
            var resultado = validadoresDoJwt.validate(jwt);
            return resultado.hasErrors() ? resultado : contaAtiva.validate(jwt);
        });
        return decoder;
    }
}
