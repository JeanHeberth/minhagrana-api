package com.br.minhagranaapi.relatorio.api;

import com.br.minhagranaapi.relatorio.service.DashboardService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("${minhagrana.api.rotas.dashboard}")
@Tag(name = "Dashboard e relatórios")
@SecurityRequirement(name = "bearerAuth")
@ApiResponse(responseCode = "401", description = "Sessão inválida ou expirada.")
public class DashboardController {

    private final DashboardService dashboard;

    public DashboardController(DashboardService dashboard) {
        this.dashboard = dashboard;
    }

    @GetMapping
    @Operation(operationId = "dashboard", summary = "Resumo do mês",
            description = "Receitas, despesas e categorias somam só lançamentos pagos, sem transferências. "
                    + "saldoTotal é o saldo atual das contas não arquivadas e não depende do mês. Os últimos 5 "
                    + "lançamentos são do mês, pagos e pendentes, sem transferências, por data e id "
                    + "decrescentes. Alertas são os orçamentos do mês em ATENCAO ou ESTOURADO, por percentual "
                    + "decrescente. História: HU-17.")
    @ApiResponse(responseCode = "200", description = "Dashboard.")
    @ApiResponse(responseCode = "400", description = "Mês inválido.")
    public DashboardResponse obter(@AuthenticationPrincipal Jwt jwt,
            @ParameterObject @Valid DashboardRequest consulta) {
        return DashboardResponse.de(dashboard.obter(jwt.getSubject(), consulta.mes()));
    }
}
