package com.br.minhagranaapi.auth.api;

import com.br.minhagranaapi.auth.service.RecuperacaoSenhaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("${minhagrana.api.rotas.auth}")
@Tag(name = "Autenticação")
@SecurityRequirements
public class RecuperacaoSenhaController {

    private final RecuperacaoSenhaService recuperacao;

    public RecuperacaoSenhaController(RecuperacaoSenhaService recuperacao) {
        this.recuperacao = recuperacao;
    }

    @PostMapping("/recuperar-senha")
    @Operation(operationId = "recuperarSenha", summary = "Pedir link de recuperação",
            description = "Envia link com token de uso único válido por 30 minutos. História: HU-06.")
    @ApiResponse(responseCode = "202", description = "Sempre 202, exista ou não o e-mail (RN15).")
    @ApiResponse(responseCode = "400", description = "Dados inválidos.")
    public ResponseEntity<Void> recuperar(@Valid @RequestBody RecuperarSenhaRequest requisicao) {
        recuperacao.solicitar(requisicao.email());
        return ResponseEntity.accepted().build();
    }

    @PostMapping("/redefinir-senha")
    @Operation(operationId = "redefinirSenha", summary = "Redefinir senha com token",
            description = "Token inválido, expirado ou já usado responde 400. História: HU-06.")
    @ApiResponse(responseCode = "204", description = "Senha alterada e todas as sessões revogadas.")
    @ApiResponse(responseCode = "400", description = "Dados inválidos ou link inválido ou expirado.")
    public ResponseEntity<Void> redefinir(@Valid @RequestBody RedefinirSenhaRequest requisicao) {
        recuperacao.redefinir(requisicao.token(), requisicao.novaSenha());
        return ResponseEntity.noContent().build();
    }
}
