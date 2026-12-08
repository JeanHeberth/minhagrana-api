package com.br.minhagranaapi.lancamento.service;

import com.br.minhagranaapi.lancamento.domain.LancamentoDetalhado;
import java.util.List;

/** Página de lançamentos (PaginaLancamentos no contrato, sem o bloco totais, que aguarda a resposta P1 do MG-61). */
public record PaginaDeLancamentos(List<LancamentoDetalhado> content, int page, int size, long totalElements,
        int totalPages) {
}
