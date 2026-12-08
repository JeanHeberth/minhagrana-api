package com.br.minhagranaapi.lancamento.api;

import com.br.minhagranaapi.lancamento.domain.Totais;
import com.br.minhagranaapi.lancamento.service.PaginaDeLancamentos;
import java.util.List;

/** Schema PaginaLancamentos do contrato. */
public record PaginaLancamentosResponse(List<LancamentoResponse> content, int page, int size, long totalElements,
        int totalPages, Totais totais) {

    public static PaginaLancamentosResponse de(PaginaDeLancamentos pagina) {
        return new PaginaLancamentosResponse(pagina.content().stream().map(LancamentoResponse::de).toList(),
                pagina.page(), pagina.size(), pagina.totalElements(), pagina.totalPages(), pagina.totais());
    }
}
