package com.br.minhagranaapi.categoria.api;

import com.br.minhagranaapi.categoria.domain.Categoria;
import com.br.minhagranaapi.categoria.domain.TipoCategoria;
import com.fasterxml.jackson.annotation.JsonInclude;

/** Schema Categoria do contrato. Ícone e cor só aparecem quando existem. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record CategoriaResponse(String id, String nome, TipoCategoria tipo, String icone, String cor, boolean padrao,
        boolean ativa) {

    public static CategoriaResponse de(Categoria categoria) {
        return new CategoriaResponse(categoria.getId(), categoria.getNome(), categoria.getTipo(), categoria.getIcone(),
                categoria.getCor(), categoria.isPadrao(), categoria.isAtiva());
    }
}
