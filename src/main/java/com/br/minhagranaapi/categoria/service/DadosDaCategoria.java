package com.br.minhagranaapi.categoria.service;

import com.br.minhagranaapi.categoria.domain.TipoCategoria;

/** Dados de criação e edição da categoria personalizada, já validados na fronteira HTTP. */
public record DadosDaCategoria(String nome, TipoCategoria tipo, String icone, String cor) {
}
