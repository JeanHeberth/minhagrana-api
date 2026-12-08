package com.br.minhagranaapi.categoria.api;

import com.br.minhagranaapi.categoria.domain.TipoCategoria;
import com.br.minhagranaapi.categoria.service.CategoriaService;
import com.br.minhagranaapi.shared.erro.CamposInvalidosException;
import com.br.minhagranaapi.shared.erro.CamposInvalidosException.CampoInvalido;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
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
@RequestMapping("${minhagrana.api.rotas.categorias}")
@Tag(name = "Categorias")
@SecurityRequirement(name = "bearerAuth")
@ApiResponse(responseCode = "401", description = "Sessão inválida ou expirada.")
public class CategoriaController {

    private static final String ID = "Id da categoria (ObjectId). Categoria de outro usuário responde 404 (RN05).";
    private static final String PADRAO = "Categorias padrão não podem ser alteradas (RN08).";
    private static final String NAO_ENCONTRADA = "Categoria não existe ou é de outro usuário (RN05).";

    private final CategoriaService categorias;
    private final Validator validador;

    public CategoriaController(CategoriaService categorias, Validator validador) {
        this.categorias = categorias;
        this.validador = validador;
    }

    @GetMapping
    @Operation(operationId = "listarCategorias", summary = "Listar categorias padrão e personalizadas",
            description = "História: HU-09.")
    @ApiResponse(responseCode = "200", description = "Categorias.")
    public List<CategoriaResponse> listar(@AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) TipoCategoria tipo,
            @Parameter(description = "true (padrão) traz só as categorias ativas; false traz todas, ativas e inativas.")
            @RequestParam(defaultValue = "true") boolean ativas) {
        return categorias.listar(jwt.getSubject(), tipo, ativas).stream().map(CategoriaResponse::de).toList();
    }

    @PostMapping
    @Operation(operationId = "criarCategoria", summary = "Criar categoria personalizada",
            description = "Nome único por usuário e tipo. História: HU-09.")
    @ApiResponse(responseCode = "201", description = "Categoria criada.")
    @ApiResponse(responseCode = "400", description = "Dados inválidos.")
    @ApiResponse(responseCode = "409", description = "Já existe uma categoria com este nome neste tipo.")
    public ResponseEntity<CategoriaResponse> criar(@AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody CategoriaRequest requisicao) {
        var criada = CategoriaResponse.de(categorias.criar(jwt.getSubject(), requisicao.paraDados()));
        var local = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(criada.id()).toUri();
        return ResponseEntity.created(local).body(criada);
    }

    /** Dono e padrão são conferidos antes do corpo: 401, 404, 403, 400, 409 (seção 6 e RNF02). */
    @PutMapping("/{id}")
    @Operation(operationId = "editarCategoria", summary = "Editar categoria personalizada", description = "História: HU-09.")
    @ApiResponse(responseCode = "200", description = "Categoria atualizada.")
    @ApiResponse(responseCode = "400", description = "Dados inválidos.")
    @ApiResponse(responseCode = "403", description = PADRAO)
    @ApiResponse(responseCode = "404", description = NAO_ENCONTRADA)
    @ApiResponse(responseCode = "409", description = "Nome repetido no tipo ou troca de tipo com lançamentos.")
    public CategoriaResponse editar(@AuthenticationPrincipal Jwt jwt, @Parameter(description = ID) @PathVariable String id,
            @RequestBody CategoriaRequest requisicao) {
        categorias.exigirPersonalizada(jwt.getSubject(), id);
        validar(requisicao);
        return CategoriaResponse.de(categorias.editar(jwt.getSubject(), id, requisicao.paraDados()));
    }

    @DeleteMapping("/{id}")
    @Operation(operationId = "excluirCategoria", summary = "Excluir categoria personalizada sem lançamentos",
            description = "Padrão responde 403; com lançamentos responde 409 e pode ser desativada (RN08). História: HU-09.")
    @ApiResponse(responseCode = "204", description = "Categoria excluída.")
    @ApiResponse(responseCode = "403", description = PADRAO)
    @ApiResponse(responseCode = "404", description = NAO_ENCONTRADA)
    @ApiResponse(responseCode = "409", description = "A categoria tem lançamentos e só pode ser desativada.")
    public ResponseEntity<Void> excluir(@AuthenticationPrincipal Jwt jwt,
            @Parameter(description = ID) @PathVariable String id) {
        categorias.excluir(jwt.getSubject(), id);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{id}/desativar")
    @Operation(operationId = "desativarCategoria", summary = "Desativar categoria", description = "História: HU-09.")
    @ApiResponse(responseCode = "204", description = "Categoria desativada.")
    @ApiResponse(responseCode = "403", description = PADRAO)
    @ApiResponse(responseCode = "404", description = NAO_ENCONTRADA)
    public ResponseEntity<Void> desativar(@AuthenticationPrincipal Jwt jwt,
            @Parameter(description = ID) @PathVariable String id) {
        categorias.desativar(jwt.getSubject(), id);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{id}/ativar")
    @Operation(operationId = "ativarCategoria", summary = "Reativar categoria", description = "História: HU-09.")
    @ApiResponse(responseCode = "204", description = "Categoria reativada.")
    @ApiResponse(responseCode = "403", description = PADRAO)
    @ApiResponse(responseCode = "404", description = NAO_ENCONTRADA)
    public ResponseEntity<Void> ativar(@AuthenticationPrincipal Jwt jwt,
            @Parameter(description = ID) @PathVariable String id) {
        categorias.ativar(jwt.getSubject(), id);
        return ResponseEntity.noContent().build();
    }

    private void validar(CategoriaRequest requisicao) {
        var erros = validador.validate(requisicao).stream()
                .map(violacao -> new CampoInvalido(violacao.getPropertyPath().toString(), violacao.getMessage()))
                .sorted(Comparator.comparing(CampoInvalido::campo))
                .toList();
        if (!erros.isEmpty()) {
            throw new CamposInvalidosException(erros);
        }
    }
}
