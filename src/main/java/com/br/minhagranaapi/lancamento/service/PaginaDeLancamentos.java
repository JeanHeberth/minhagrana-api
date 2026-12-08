package com.br.minhagranaapi.lancamento.service;

import com.br.minhagranaapi.lancamento.domain.LancamentoDetalhado;
import com.br.minhagranaapi.lancamento.domain.Totais;
import java.util.List;

/** Página de lançamentos (PaginaLancamentos no contrato), com os totais do filtro inteiro, não só da página. */
public record PaginaDeLancamentos(List<LancamentoDetalhado> content, int page, int size, long totalElements,
        int totalPages, Totais totais) {
}
