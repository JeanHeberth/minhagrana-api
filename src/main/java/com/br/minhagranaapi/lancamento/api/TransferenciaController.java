package com.br.minhagranaapi.lancamento.api;

import com.br.minhagranaapi.lancamento.service.TransferenciaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/** Ordem de respostas: 401, 400 (corpo), 404 (contas do usuário), 422 (decisão D5 do MG-69, RNF02). */
@RestController
@RequestMapping("${minhagrana.api.rotas.transferencias}")
@Tag(name = "Transferências")
@SecurityRequirement(name = "bearerAuth")
@ApiResponse(responseCode = "401", description = "Sessão inválida ou expirada.")
public class TransferenciaController {

    private final TransferenciaService transferencias;

    public TransferenciaController(TransferenciaService transferencias) {
        this.transferencias = transferencias;
    }

    @PostMapping
    @Operation(operationId = "criarTransferencia", summary = "Transferir entre contas",
            description = "Mesma conta de origem e destino ou conta arquivada respondem 422. Gravada numa transação "
                    + "(RN10). História: HU-13.")
    @ApiResponse(responseCode = "201", description = "Transferência criada com os dois lançamentos ligados.")
    @ApiResponse(responseCode = "400", description = "Dados inválidos (RN03, RN14, descrição acima de 120).")
    @ApiResponse(responseCode = "404", description = "Conta não existe ou é de outro usuário (RN05).")
    @ApiResponse(responseCode = "422", description = "Mesma conta ou conta arquivada (RN07, RN10).")
    public ResponseEntity<TransferenciaResponse> criar(@AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody TransferenciaRequest requisicao) {
        var criada = TransferenciaResponse.de(
                transferencias.criar(jwt.getSubject(), requisicao.paraNovaTransferencia()));
        var local = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(criada.id()).toUri();
        return ResponseEntity.created(local).body(criada);
    }

    @DeleteMapping("/{id}")
    @Operation(operationId = "excluirTransferencia", summary = "Excluir transferência",
            description = "Exclui os dois lados. História: HU-13.")
    @ApiResponse(responseCode = "204", description = "Os dois lados foram excluídos.")
    @ApiResponse(responseCode = "404", description = "Transferência não existe ou é de outro usuário (RN05).")
    public ResponseEntity<Void> excluir(@AuthenticationPrincipal Jwt jwt,
            @Parameter(description = "Id da transferência (transferenciaId). Id de outro usuário responde 404 (RN05).")
            @PathVariable String id) {
        transferencias.excluir(jwt.getSubject(), id);
        return ResponseEntity.noContent().build();
    }
}
