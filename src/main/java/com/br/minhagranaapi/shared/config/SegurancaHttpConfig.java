package com.br.minhagranaapi.shared.config;

import com.br.minhagranaapi.shared.erro.CredencialInvalidaException;
import java.util.Arrays;
import java.util.List;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.servlet.HandlerExceptionResolver;

@Configuration(proxyBeanMethods = false)
public class SegurancaHttpConfig {

    @Bean
    SecurityFilterChain segurancaHttp(HttpSecurity http,
            @Value("${minhagrana.api.prefixo}${minhagrana.api.rotas.auth}") String caminhoAuth,
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver erros) throws Exception {
        var rotasAuth = PathPatternRequestMatcher.withDefaults().matcher(caminhoAuth + "/**");
        var resolverBearer = new DefaultBearerTokenResolver();
        var desafioBearer = new BearerTokenAuthenticationEntryPoint();
        return http.cors(cors -> {})
                // O único cookie de autenticação é restrito às rotas /auth e tem SameSite=Strict.
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(sessao -> sessao.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(acesso -> acesso.requestMatchers(rotasAuth).permitAll()
                        .requestMatchers("/actuator/health", "/actuator/info", "/actuator/prometheus",
                                "/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs", "/v3/api-docs/**").permitAll()
                        .anyRequest().authenticated())
                .oauth2ResourceServer(oauth -> oauth.jwt(jwt -> {})
                        .bearerTokenResolver(requisicao -> rotasAuth.matches(requisicao)
                                ? null : resolverBearer.resolve(requisicao))
                        .authenticationEntryPoint((requisicao, resposta, erro) -> {
                            desafioBearer.commence(requisicao, resposta, erro);
                            // O desafio indica Bearer e o corpo segue o contrato Problem Details.
                            erros.resolveException(requisicao, resposta, null, new CredencialInvalidaException());
                        }))
                .build();
    }

    @Bean
    UrlBasedCorsConfigurationSource corsConfigurationSource(
            @Value("${minhagrana.auth.origens-permitidas}") String origens) {
        var cors = new CorsConfiguration();
        cors.setAllowedOrigins(Arrays.stream(origens.split(",")).map(String::strip).filter(origem -> !origem.isEmpty()).toList());
        cors.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE"));
        cors.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        cors.setExposedHeaders(List.of("Retry-After", "Location", "X-Trace-Id", "Content-Disposition"));
        cors.setAllowCredentials(true);
        cors.validateAllowCredentials();
        var fonte = new UrlBasedCorsConfigurationSource();
        fonte.registerCorsConfiguration("/**", cors);
        return fonte;
    }
}
