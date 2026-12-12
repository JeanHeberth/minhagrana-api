package com.br.minhagranaapi.orcamento.api;

import com.br.minhagranaapi.orcamento.service.OrcamentoService;
import com.br.minhagranaapi.shared.web.ValidadorDeCorpo;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("${minhagrana.api.rotas.orcamentos}")
@Tag(name = "Orçamentos")
@SecurityRequirement(name = "bearerAuth")
@ApiResponse(responseCode = "401", description = "Sessão inválida ou expirada.")
public class OrcamentoController {

    private static final String ID = "Id do orçamento (ObjectId). Orçamento de outro usuário responde 404 (RN05).";

    private final OrcamentoService orcamentos;
    private final ValidadorDeCorpo corpo;

    public OrcamentoController(OrcamentoService orcamentos, ValidadorDeCorpo corpo) {
        this.orcamentos = orcamentos;
        this.corpo = corpo;
    }

    @GetMapping
    @Operation(operationId = "listarOrcamentos", summary = "Listar orçamentos do mês com gasto e status",
            description = "Gasto soma as despesas pagas e pendentes da categoria no mês; status segue a RN13. "
                    + "História: HU-15, HU-16.")
    @ApiResponse(responseCode = "200", description = "Orçamentos.")
    @ApiResponse(responseCode = "400", description = "Mês inválido.")
    public List<OrcamentoResponse> listar(@AuthenticationPrincipal Jwt jwt,
            @ParameterObject @Valid ListagemOrcamentosRequest consulta) {
        return orcamentos.listar(jwt.getSubject(), consulta.mes()).stream().map(OrcamentoResponse::de).toList();
    }

    @PostMapping
    @Operation(operationId = "criarOrcamento", summary = "Criar orçamento",
            description = "Categoria de receita responde 422; segundo orçamento da mesma categoria e mês responde 409 "
                    + "(RN12). História: HU-15.")
    @ApiResponse(responseCode = "201", description = "Orçamento criado.")
    @ApiResponse(responseCode = "400", description = "Dados inválidos (RN03).")
    @ApiResponse(responseCode = "404", description = "Categoria não existe ou é de outro usuário (RN05).")
    @ApiResponse(responseCode = "409", description = "Já existe orçamento desta categoria neste mês (RN12).")
    @ApiResponse(responseCode = "422", description = "Categoria de receita (RN12).")
    public ResponseEntity<OrcamentoResponse> criar(@AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody OrcamentoRequest requisicao) {
        var criado = OrcamentoResponse.de(orcamentos.criar(jwt.getSubject(), requisicao.categoriaId(),
                requisicao.mes(), requisicao.valorLimite()));
        var local = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(criado.id()).toUri();
        return ResponseEntity.created(local).body(criado);
    }

    @PostMapping("/copiar")
    @Operation(operationId = "copiarOrcamentos", summary = "Copiar orçamentos de um mês para outro",
            description = "Copia só categorias de despesa ativas; categorias que já têm orçamento no destino são "
                    + "mantidas. Origem sem orçamentos responde 201 com lista vazia. Meses iguais respondem 400. "
                    + "História: HU-15.")
    @ApiResponse(responseCode = "201", description = "Orçamentos criados no mês de destino.")
    @ApiResponse(responseCode = "400", description = "Mês inválido, ausente ou igual ao de origem.")
    public ResponseEntity<List<OrcamentoResponse>> copiar(@AuthenticationPrincipal Jwt jwt,
            @ParameterObject @Valid CopiaDeOrcamentosRequest consulta) {
        var copiados = orcamentos.copiar(jwt.getSubject(), consulta.de(), consulta.para()).stream()
                .map(OrcamentoResponse::de).toList();
        return ResponseEntity.status(201).body(copiados);
    }

    /** O dono é conferido antes do corpo, na ordem do contrato: 401, 404, 400. */
    @PutMapping("/{id}")
    @Operation(operationId = "editarOrcamento", summary = "Alterar limite",
            description = "Só o limite muda; mês e categoria não. História: HU-15.")
    @ApiResponse(responseCode = "200", description = "Orçamento atualizado.")
    @ApiResponse(responseCode = "400", description = "Limite inválido (RN03).")
    @ApiResponse(responseCode = "404", description = "Orçamento não existe ou é de outro usuário (RN05).")
    public OrcamentoResponse editar(@AuthenticationPrincipal Jwt jwt,
            @Parameter(description = ID) @PathVariable String id,
            @RequestBody @Schema(implementation = OrcamentoUpdateRequest.class) OrcamentoUpdateRequest requisicao) {
        orcamentos.exigir(jwt.getSubject(), id);
        corpo.validar(requisicao);
        return OrcamentoResponse.de(orcamentos.editar(jwt.getSubject(), id, requisicao.valorLimite()));
    }

    @DeleteMapping("/{id}")
    @Operation(operationId = "excluirOrcamento", summary = "Excluir orçamento", description = "História: HU-15.")
    @ApiResponse(responseCode = "204", description = "Orçamento excluído.")
    @ApiResponse(responseCode = "404", description = "Orçamento não existe ou é de outro usuário (RN05).")
    public ResponseEntity<Void> excluir(@AuthenticationPrincipal Jwt jwt,
            @Parameter(description = ID) @PathVariable String id) {
        orcamentos.excluir(jwt.getSubject(), id);
        return ResponseEntity.noContent().build();
    }
}
