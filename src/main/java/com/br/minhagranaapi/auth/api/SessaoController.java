package com.br.minhagranaapi.auth.api;

import static com.br.minhagranaapi.auth.service.SessaoService.VALIDADE_REFRESH;

import com.br.minhagranaapi.auth.service.SessaoService;
import com.br.minhagranaapi.auth.service.TokensDaSessao;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("${minhagrana.api.rotas.auth}")
@Tag(name = "Autenticação")
@SecurityRequirements
public class SessaoController {

    private static final String COOKIE_REFRESH = "refreshToken";

    private final SessaoService sessoes;
    private final String caminhoDoCookie;
    private final boolean cookieSeguro;

    public SessaoController(SessaoService sessoes,
            @Value("${minhagrana.api.prefixo}${minhagrana.api.rotas.auth}") String caminhoDoCookie,
            @Value("${minhagrana.auth.cookie-seguro}") boolean cookieSeguro) {
        this.sessoes = sessoes;
        this.caminhoDoCookie = caminhoDoCookie;
        this.cookieSeguro = cookieSeguro;
    }

    @PostMapping("/login")
    @Operation(operationId = "login", summary = "Entrar")
    @ApiResponse(responseCode = "200", description = "Sessão criada.")
    @ApiResponse(responseCode = "400", description = "Dados inválidos.")
    @ApiResponse(responseCode = "401", description = "Credenciais inválidas.")
    @ApiResponse(responseCode = "429", description = "Login temporariamente bloqueado (RN16).")
    public ResponseEntity<TokenResponse> entrar(@Valid @RequestBody LoginRequest requisicao) {
        return responderComTokens(sessoes.entrar(requisicao.email(), requisicao.senha()));
    }

    @PostMapping("/refresh")
    @Operation(operationId = "renovarSessao", summary = "Renovar sessão")
    @ApiResponse(responseCode = "200", description = "Novo par de tokens.")
    @ApiResponse(responseCode = "400", description = "Corpo da requisição inválido.")
    @ApiResponse(responseCode = "401", description = "Refresh token inválido, expirado, revogado ou reutilizado.")
    public ResponseEntity<TokenResponse> renovar(@RequestBody(required = false) RefreshRequest requisicao,
            @CookieValue(name = COOKIE_REFRESH, required = false) String cookie) {
        return responderComTokens(sessoes.renovar(tokenDaRequisicao(requisicao, cookie)));
    }

    @PostMapping("/logout")
    @Operation(operationId = "logout", summary = "Sair")
    @ApiResponse(responseCode = "204", description = "Refresh token revogado.")
    @ApiResponse(responseCode = "400", description = "Corpo da requisição inválido.")
    @ApiResponse(responseCode = "401", description = "Refresh token inválido, expirado ou já revogado.")
    public ResponseEntity<Void> sair(@RequestBody(required = false) RefreshRequest requisicao,
            @CookieValue(name = COOKIE_REFRESH, required = false) String cookie) {
        sessoes.sair(tokenDaRequisicao(requisicao, cookie));
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, cookie("", Duration.ZERO)).build();
    }

    private ResponseEntity<TokenResponse> responderComTokens(TokensDaSessao tokens) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .header(HttpHeaders.SET_COOKIE, cookie(tokens.refreshToken(), VALIDADE_REFRESH))
                .body(TokenResponse.de(tokens));
    }

    private String cookie(String token, Duration idade) {
        return ResponseCookie.from(COOKIE_REFRESH, token).path(caminhoDoCookie).httpOnly(true)
                .secure(cookieSeguro).sameSite("Strict").maxAge(idade).build().toString();
    }

    private static String tokenDaRequisicao(RefreshRequest requisicao, String cookie) {
        return requisicao != null && requisicao.refreshToken() != null ? requisicao.refreshToken() : cookie;
    }
}
