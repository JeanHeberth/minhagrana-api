package com.br.minhagranaapi.lancamento.service;

import com.br.minhagranaapi.lancamento.domain.TipoLancamento;
import java.time.LocalDate;

/** Filtros de GET /lancamentos já validados na fronteira. Nulos não filtram; o período tem padrão (HU-11). */
public record FiltroDeLancamentos(LocalDate inicio, LocalDate fim, String contaId, String categoriaId,
        TipoLancamento tipo, Boolean pago, String busca) {
}
