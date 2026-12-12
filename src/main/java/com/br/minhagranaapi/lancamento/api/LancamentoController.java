package com.br.minhagranaapi.lancamento.api;

import com.br.minhagranaapi.lancamento.service.LancamentoService;
import com.br.minhagranaapi.orcamento.service.OrcamentoService;
import com.br.minhagranaapi.shared.web.ValidadorDeCorpo;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springdoc.core.annotations.ParameterObject;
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
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("${minhagrana.api.rotas.lancamentos}")
@Tag(name = "Lançamentos")
@SecurityRequirement(name = "bearerAuth")
@ApiResponse(responseCode = "401", description = "Sessão inválida ou expirada.")
public class LancamentoController {

    private static final String ID = "Id do lançamento (ObjectId). Lançamento de outro usuário responde 404 (RN05).";

    private final LancamentoService lancamentos;
    private final OrcamentoService orcamentos;
    private final ValidadorDeCorpo corpo;

    public LancamentoController(LancamentoService lancamentos, OrcamentoService orcamentos, ValidadorDeCorpo corpo) {
        this.lancamentos = lancamentos;
        this.orcamentos = orcamentos;
        this.corpo = corpo;
    }

    @GetMapping
    @Operation(operationId = "listarLancamentos", summary = "Listar lançamentos com filtros e totais",
            description = "Padrão: mês atual, data decrescente, 20 por página. Início depois do fim responde 400. "
                    + "História: HU-11.")
    @ApiResponse(responseCode = "200", description = "Página de lançamentos.")
    @ApiResponse(responseCode = "400", description = "Parâmetro inválido ou início depois do fim.")
    public PaginaLancamentosResponse listar(@AuthenticationPrincipal Jwt jwt,
            @ParameterObject @Valid ListagemRequest consulta) {
        return PaginaLancamentosResponse.de(lancamentos.listar(jwt.getSubject(), consulta.paraFiltro(),
                consulta.ordenacao(), consulta.pagina(), consulta.tamanho()));
    }

    @PostMapping
    @Operation(operationId = "criarLancamento", summary = "Registrar receita ou despesa",
            description = "Conta arquivada, categoria desativada ou de tipo diferente respondem 422 (RN07, RN09). "
                    + "Conta ou categoria inexistente ou de outro usuário responde 404. História: HU-10.")
    @ApiResponse(responseCode = "201", description = "Lançamento criado.")
    @ApiResponse(responseCode = "400", description = "Dados inválidos (RN03, RN11, RN14).")
    @ApiResponse(responseCode = "404", description = "Conta ou categoria não existe ou é de outro usuário (RN05).")
    @ApiResponse(responseCode = "422", description = "Regra de negócio violada (RN07, RN09).")
    public ResponseEntity<LancamentoResponse> criar(@AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody LancamentoRequest requisicao) {
        var dados = requisicao.paraNovoLancamento();
        var antes = orcamentos.statusDoMes(jwt.getSubject(), dados.categoriaId(), dados.data());
        var detalhado = lancamentos.criar(jwt.getSubject(), dados);
        var alerta = orcamentos.alertaApos(jwt.getSubject(), dados.categoriaId(), dados.data(), antes);
        var criado = LancamentoResponse.de(detalhado, alerta.orElse(null));
        var local = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(criado.id()).toUri();
        return ResponseEntity.created(local).body(criado);
    }

    /** O dono é conferido antes do corpo, na ordem do contrato: 401, 404, 400, 422. */
    @PutMapping("/{id}")
    @Operation(operationId = "editarLancamento", summary = "Editar lançamento",
            description = "Os saldos das contas envolvidas são recalculados, inclusive na troca de conta. "
                    + "História: HU-12.")
    @ApiResponse(responseCode = "200", description = "Lançamento atualizado; saldos recalculados.")
    @ApiResponse(responseCode = "400", description = "Dados inválidos (RN03, RN14).")
    @ApiResponse(responseCode = "404", description = "Lançamento, conta ou categoria não existe ou é de outro usuário.")
    @ApiResponse(responseCode = "422", description = "Lado de transferência, troca para conta arquivada ou categoria "
            + "desativada, ou categoria de tipo diferente (RN07, RN09).")
    public LancamentoResponse editar(@AuthenticationPrincipal Jwt jwt,
            @Parameter(description = ID) @PathVariable String id, @RequestBody LancamentoUpdateRequest requisicao) {
        lancamentos.exigirLancamento(jwt.getSubject(), id);
        corpo.validar(requisicao);
        var dados = requisicao.paraEdicao();
        var antes = orcamentos.statusDoMes(jwt.getSubject(), dados.categoriaId(), dados.data());
        var detalhado = lancamentos.editar(jwt.getSubject(), id, dados);
        var alerta = orcamentos.alertaApos(jwt.getSubject(), dados.categoriaId(), dados.data(), antes);
        return LancamentoResponse.de(detalhado, alerta.orElse(null));
    }

    @GetMapping("/{id}")
    @Operation(operationId = "detalharLancamento", summary = "Detalhar lançamento", description = "História: HU-12.")
    @ApiResponse(responseCode = "200", description = "Lançamento.")
    @ApiResponse(responseCode = "404", description = "Lançamento não existe ou é de outro usuário (RN05).")
    public LancamentoResponse detalhar(@AuthenticationPrincipal Jwt jwt,
            @Parameter(description = ID) @PathVariable String id) {
        return LancamentoResponse.de(lancamentos.detalharLancamento(jwt.getSubject(), id));
    }

    /** O escopo vale para parcelas; em lançamento sem parcelamento, qualquer escopo válido exclui só ele (D6 do MG-65). */
    @DeleteMapping("/{id}")
    @Operation(operationId = "excluirLancamento", summary = "Excluir lançamento", description = "História: HU-12, HU-14.")
    @ApiResponse(responseCode = "204", description = "Lançamento excluído.")
    @ApiResponse(responseCode = "400", description = "Escopo fora de ESTA, FUTURAS ou TODAS.")
    @ApiResponse(responseCode = "404", description = "Lançamento não existe ou é de outro usuário (RN05).")
    public ResponseEntity<Void> excluir(@AuthenticationPrincipal Jwt jwt,
            @Parameter(description = ID) @PathVariable String id, @ParameterObject @Valid ExclusaoRequest consulta) {
        lancamentos.excluir(jwt.getSubject(), id, consulta.escopo());
        return ResponseEntity.noContent().build();
    }

    /** O dono é conferido antes do corpo, na ordem do contrato: 401, 404, 400. */
    @PatchMapping("/{id}/pagar")
    @Operation(operationId = "pagarLancamento", summary = "Marcar como pago",
            description = "A data enviada substitui a do lançamento; sem data, ela não muda. História: HU-10.")
    @ApiResponse(responseCode = "200", description = "Lançamento pago; o saldo passa a considerá-lo.")
    @ApiResponse(responseCode = "400", description = "Data fora da RN14.")
    @ApiResponse(responseCode = "404", description = "Lançamento não existe ou é de outro usuário (RN05).")
    public LancamentoResponse pagar(@AuthenticationPrincipal Jwt jwt,
            @Parameter(description = ID) @PathVariable String id,
            @RequestBody(required = false) PagarRequest requisicao) {
        lancamentos.exigirLancamento(jwt.getSubject(), id);
        if (requisicao == null) {
            return LancamentoResponse.de(lancamentos.pagar(jwt.getSubject(), id, null));
        }
        corpo.validar(requisicao);
        return LancamentoResponse.de(lancamentos.pagar(jwt.getSubject(), id, requisicao.data()));
    }
}
