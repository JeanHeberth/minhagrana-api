package com.br.minhagranaapi.usuario.api;

import static com.br.minhagranaapi.auth.service.SessaoService.VALIDADE_REFRESH;

import com.br.minhagranaapi.auth.api.TokenResponse;
import com.br.minhagranaapi.shared.seguranca.CookieDeRefresh;
import com.br.minhagranaapi.usuario.service.PerfilService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("${minhagrana.api.rotas.usuarios}/me")
@Tag(name = "Usuário")
@SecurityRequirement(name = "bearerAuth")
@ApiResponse(responseCode = "401", description = "Sessão inválida ou expirada.")
public class PerfilController {

    private final PerfilService perfis;
    private final CookieDeRefresh cookieDeRefresh;

    public PerfilController(PerfilService perfis, CookieDeRefresh cookieDeRefresh) {
        this.perfis = perfis;
        this.cookieDeRefresh = cookieDeRefresh;
    }

    @GetMapping
    @Operation(operationId = "consultarUsuario", summary = "Consultar meus dados")
    @ApiResponse(responseCode = "200", description = "Dados do usuário logado.")
    public ResponseEntity<UsuarioResponse> consultar(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(UsuarioResponse.de(perfis.consultar(jwt.getSubject())));
    }

    @PutMapping
    @Operation(operationId = "atualizarUsuario", summary = "Alterar meu nome")
    @ApiResponse(responseCode = "200", description = "Usuário atualizado.")
    @ApiResponse(responseCode = "400", description = "Nome inválido.")
    public ResponseEntity<UsuarioResponse> alterarNome(@AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody AtualizarUsuarioRequest requisicao) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(UsuarioResponse.de(perfis.alterarNome(jwt.getSubject(), requisicao.nome())));
    }

    @PutMapping("/senha")
    @Operation(operationId = "trocarSenha", summary = "Trocar senha")
    @ApiResponse(responseCode = "200", description = "Senha trocada. Os refresh tokens anteriores foram revogados.")
    @ApiResponse(responseCode = "400", description = "Senha atual incorreta ou nova senha inválida.")
    public ResponseEntity<TokenResponse> trocarSenha(@AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody TrocarSenhaRequest requisicao) {
        var tokens = perfis.trocarSenha(jwt.getSubject(), requisicao.senhaAtual(), requisicao.novaSenha());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .header(HttpHeaders.SET_COOKIE, cookieDeRefresh.criar(tokens.refreshToken(), VALIDADE_REFRESH))
                .body(TokenResponse.de(tokens));
    }

    @DeleteMapping
    @Operation(operationId = "excluirUsuario", summary = "Excluir minha conta e todos os dados")
    @ApiResponse(responseCode = "204", description = "Conta e dados removidos em uma transação (RN19).")
    @ApiResponse(responseCode = "400", description = "Senha ausente ou incorreta.")
    public ResponseEntity<Void> excluir(@AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody ExcluirUsuarioRequest requisicao) {
        perfis.excluir(jwt.getSubject(), requisicao.senha());
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, cookieDeRefresh.remover()).build();
    }
}
