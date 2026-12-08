package com.br.minhagranaapi.lancamento.api;

import com.br.minhagranaapi.lancamento.service.PaginaDeLancamentos;
import java.util.List;

/** Schema PaginaLancamentos do contrato (o bloco totais aguarda a resposta P1 do PO no MG-61). */
public record PaginaLancamentosResponse(List<LancamentoResponse> content, int page, int size, long totalElements,
        int totalPages) {

    public static PaginaLancamentosResponse de(PaginaDeLancamentos pagina) {
        return new PaginaLancamentosResponse(pagina.content().stream().map(LancamentoResponse::de).toList(),
                pagina.page(), pagina.size(), pagina.totalElements(), pagina.totalPages());
    }
}
