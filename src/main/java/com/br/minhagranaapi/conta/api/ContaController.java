package com.br.minhagranaapi.conta.api;

import com.br.minhagranaapi.conta.service.ContaService;
import com.br.minhagranaapi.shared.erro.CamposInvalidosException;
import com.br.minhagranaapi.shared.erro.CamposInvalidosException.CampoInvalido;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.Validator;
import java.util.Comparator;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("${minhagrana.api.rotas.contas}")
@Tag(name = "Contas")
@SecurityRequirement(name = "bearerAuth")
@ApiResponse(responseCode = "401", description = "Sessão inválida ou expirada.")
public class ContaController {

    private static final String ID = "Id da conta (ObjectId). Conta de outro usuário responde 404 (RN05).";

    private final ContaService contas;
    private final Validator validador;

    public ContaController(ContaService contas, Validator validador) {
        this.contas = contas;
        this.validador = validador;
    }

    @GetMapping
    @Operation(operationId = "listarContas", summary = "Listar contas com saldo atual", description = "História: HU-08.")
    @ApiResponse(responseCode = "200", description = "Contas do usuário.")
    public List<ContaResponse> listar(@AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "false") boolean incluirArquivadas) {
        return contas.listar(jwt.getSubject(), incluirArquivadas).stream().map(ContaResponse::de).toList();
    }

    @PostMapping
    @Operation(operationId = "criarConta", summary = "Criar conta", description = "Nome único por usuário. História: HU-08.")
    @ApiResponse(responseCode = "201", description = "Conta criada.")
    @ApiResponse(responseCode = "400", description = "Dados inválidos.")
    @ApiResponse(responseCode = "409", description = "Já existe uma conta com este nome.")
    public ResponseEntity<ContaResponse> criar(@AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody ContaRequest requisicao) {
        var criada = ContaResponse.de(contas.criar(jwt.getSubject(), requisicao.paraDados()));
        var local = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(criada.id()).toUri();
        return ResponseEntity.created(local).body(criada);
    }

    @GetMapping("/{id}")
    @Operation(operationId = "detalharConta", summary = "Detalhar conta", description = "História: HU-08.")
    @ApiResponse(responseCode = "200", description = "Conta.")
    @ApiResponse(responseCode = "404", description = "Conta não existe ou é de outro usuário (RN05).")
    public ContaResponse detalhar(@AuthenticationPrincipal Jwt jwt, @Parameter(description = ID) @PathVariable String id) {
        return ContaResponse.de(contas.detalhar(jwt.getSubject(), id));
    }

    /** O dono é conferido antes do corpo, na ordem do contrato: 401, 404, 400, 409. */
    @PutMapping("/{id}")
    @Operation(operationId = "editarConta", summary = "Editar conta", description = "História: HU-08.")
    @ApiResponse(responseCode = "200", description = "Conta atualizada.")
    @ApiResponse(responseCode = "400", description = "Dados inválidos.")
    @ApiResponse(responseCode = "404", description = "Conta não existe ou é de outro usuário (RN05).")
    @ApiResponse(responseCode = "409", description = "Já existe uma conta com este nome.")
    public ContaResponse editar(@AuthenticationPrincipal Jwt jwt, @Parameter(description = ID) @PathVariable String id,
            @RequestBody @Schema(implementation = ContaRequest.class) ContaRequest requisicao) {
        contas.detalhar(jwt.getSubject(), id);
        validar(requisicao);
        return ContaResponse.de(contas.editar(jwt.getSubject(), id, requisicao.paraDados()));
    }

    @DeleteMapping("/{id}")
    @Operation(operationId = "excluirConta", summary = "Excluir conta sem lançamentos",
            description = "Conta com lançamentos responde 409; use arquivar (RN06). História: HU-08.")
    @ApiResponse(responseCode = "204", description = "Conta excluída.")
    @ApiResponse(responseCode = "404", description = "Conta não existe ou é de outro usuário (RN05).")
    @ApiResponse(responseCode = "409", description = "A conta tem lançamentos e só pode ser arquivada.")
    public ResponseEntity<Void> excluir(@AuthenticationPrincipal Jwt jwt,
            @Parameter(description = ID) @PathVariable String id) {
        contas.excluir(jwt.getSubject(), id);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{id}/arquivar")
    @Operation(operationId = "arquivarConta", summary = "Arquivar conta", description = "História: HU-08.")
    @ApiResponse(responseCode = "204", description = "Conta arquivada. Não recebe novos lançamentos (RN07).")
    @ApiResponse(responseCode = "404", description = "Conta não existe ou é de outro usuário (RN05).")
    public ResponseEntity<Void> arquivar(@AuthenticationPrincipal Jwt jwt,
            @Parameter(description = ID) @PathVariable String id) {
        contas.arquivar(jwt.getSubject(), id);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{id}/desarquivar")
    @Operation(operationId = "desarquivarConta", summary = "Desarquivar conta", description = "História: HU-08.")
    @ApiResponse(responseCode = "204", description = "Conta reativada.")
    @ApiResponse(responseCode = "404", description = "Conta não existe ou é de outro usuário (RN05).")
    public ResponseEntity<Void> desarquivar(@AuthenticationPrincipal Jwt jwt,
            @Parameter(description = ID) @PathVariable String id) {
        contas.desarquivar(jwt.getSubject(), id);
        return ResponseEntity.noContent().build();
    }

    private void validar(ContaRequest requisicao) {
        var erros = validador.validate(requisicao).stream()
                .map(violacao -> new CampoInvalido(violacao.getPropertyPath().toString(), violacao.getMessage()))
                .sorted(Comparator.comparing(CampoInvalido::campo))
                .toList();
        if (!erros.isEmpty()) {
            throw new CamposInvalidosException(erros);
        }
    }
}
