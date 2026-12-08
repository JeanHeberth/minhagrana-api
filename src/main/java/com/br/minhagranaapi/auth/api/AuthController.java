package com.br.minhagranaapi.auth.api;

import com.br.minhagranaapi.auth.service.CadastroService;
import com.br.minhagranaapi.usuario.api.UsuarioResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("${minhagrana.api.rotas.auth}")
@Tag(name = "Autenticação")
public class AuthController {

    private final CadastroService cadastro;
    private final String caminhoDoUsuarioLogado;

    public AuthController(CadastroService cadastro,
            @Value("${minhagrana.api.prefixo}${minhagrana.api.rotas.usuarios}/me") String caminhoDoUsuarioLogado) {
        this.cadastro = cadastro;
        this.caminhoDoUsuarioLogado = caminhoDoUsuarioLogado;
    }

    @PostMapping("/cadastro")
    @Operation(operationId = "cadastrar", summary = "Cadastrar usuário",
            description = "E-mail único sem diferenciar maiúsculas (RN01). A senha nunca é devolvida. História: HU-04.")
    @ApiResponse(responseCode = "201", description = "Usuário criado com as categorias padrão.")
    @ApiResponse(responseCode = "400", description = "Dados inválidos (inclui senha fora da RN02).")
    @ApiResponse(responseCode = "409", description = "E-mail já cadastrado.")
    @SecurityRequirements
    public ResponseEntity<UsuarioResponse> cadastrar(@Valid @RequestBody CadastroRequest requisicao) {
        var usuario = cadastro.cadastrar(requisicao.paraNovoUsuario());
        var local = ServletUriComponentsBuilder.fromCurrentContextPath().path(caminhoDoUsuarioLogado).build().toUri();
        return ResponseEntity.created(local).body(UsuarioResponse.de(usuario));
    }
}
