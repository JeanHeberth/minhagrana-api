package com.br.minhagranaapi.relatorio.api;

import com.br.minhagranaapi.relatorio.service.MesDaEvolucao;
import com.br.minhagranaapi.relatorio.service.RelatorioDeCategorias;
import com.br.minhagranaapi.relatorio.service.RelatorioService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("${minhagrana.api.rotas.relatorios}")
@Tag(name = "Dashboard e relatórios")
@SecurityRequirement(name = "bearerAuth")
@ApiResponse(responseCode = "401", description = "Sessão inválida ou expirada.")
public class RelatorioController {

    private static final MediaType CSV = MediaType.parseMediaType("text/csv;charset=UTF-8");

    private final RelatorioService relatorios;

    public RelatorioController(RelatorioService relatorios) {
        this.relatorios = relatorios;
    }

    @GetMapping("/categorias")
    @Operation(operationId = "relatorioCategorias", summary = "Totais por categoria no período",
            description = "Soma só lançamentos pagos, sem transferências. Percentual = valor da categoria sobre o "
                    + "total do tipo no período. História: HU-18.")
    @ApiResponse(responseCode = "200", description = "Relatório.")
    @ApiResponse(responseCode = "400", description = "Período, datas (RN14) ou tipo inválidos.")
    public RelatorioDeCategorias categorias(@AuthenticationPrincipal Jwt jwt,
            @ParameterObject @Valid CategoriasRequest consulta) {
        return relatorios.categorias(jwt.getSubject(), consulta.inicio(), consulta.fim(), consulta.tipo());
    }

    @GetMapping("/evolucao")
    @Operation(operationId = "relatorioEvolucao", summary = "Receitas e despesas por mês",
            description = "Últimos 6 ou 12 meses, até o mês atual, em ordem crescente; meses sem movimento saem com "
                    + "0,00. Soma só lançamentos pagos, sem transferências. História: HU-18.")
    @ApiResponse(responseCode = "200", description = "Evolução mensal.")
    @ApiResponse(responseCode = "400", description = "meses diferente de 6 ou 12.")
    public EvolucaoResponse evolucao(@AuthenticationPrincipal Jwt jwt, @ParameterObject @Valid EvolucaoRequest consulta) {
        return new EvolucaoResponse(relatorios.evolucao(jwt.getSubject(), consulta.meses()));
    }

    @GetMapping("/lancamentos.csv")
    @Operation(operationId = "exportarCsv", summary = "Exportar lançamentos em CSV",
            description = "Pagos e pendentes do período, sem transferências, sem limite de período. "
                    + "História: HU-18.")
    @ApiResponse(responseCode = "200", description = "CSV com separador ';', UTF-8 com BOM e vírgula decimal.",
            content = @io.swagger.v3.oas.annotations.media.Content(mediaType = "text/csv"))
    @ApiResponse(responseCode = "400", description = "Período ou datas (RN14) inválidos.")
    public ResponseEntity<byte[]> exportar(@AuthenticationPrincipal Jwt jwt,
            @ParameterObject @Valid PeriodoRequest consulta) {
        var exportacao = relatorios.exportar(jwt.getSubject(), consulta.inicio(), consulta.fim());
        var disposicao = ContentDisposition.attachment().filename(exportacao.nomeDoArquivo()).build();
        return ResponseEntity.ok().contentType(CSV).header(HttpHeaders.CONTENT_DISPOSITION, disposicao.toString())
                .body(exportacao.conteudo());
    }

    /** Resposta de /relatorios/evolucao (schema RelatorioEvolucao). */
    public record EvolucaoResponse(List<MesDaEvolucao> meses) {
    }
}
