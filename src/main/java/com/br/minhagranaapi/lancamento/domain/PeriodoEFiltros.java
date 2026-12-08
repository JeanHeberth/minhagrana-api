package com.br.minhagranaapi.lancamento.domain;

/**
 * Filtros com o período resolvido (datas AAAA-MM-DD inclusivas), usados pela consulta. A busca é um trecho da
 * descrição, sem diferenciar maiúsculas.
 */
public record PeriodoEFiltros(String inicio, String fim, String contaId, String categoriaId, TipoLancamento tipo,
        Boolean pago, String busca) {
}
