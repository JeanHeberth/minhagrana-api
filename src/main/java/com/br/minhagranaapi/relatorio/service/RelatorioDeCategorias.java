package com.br.minhagranaapi.relatorio.service;

import com.br.minhagranaapi.categoria.domain.TipoCategoria;
import com.br.minhagranaapi.lancamento.domain.Referencia;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record RelatorioDeCategorias(LocalDate inicio, LocalDate fim, TipoCategoria tipo, BigDecimal total,
        List<Item> itens) {

    public record Item(Referencia categoria, BigDecimal valor, BigDecimal percentual) {
    }
}
