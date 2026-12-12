package com.br.minhagranaapi.relatorio.api;

import com.br.minhagranaapi.categoria.domain.TipoCategoria;
import com.br.minhagranaapi.shared.validacao.DataRn14;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;

/** Parâmetros de GET /relatorios/categorias. Nulos usam o mês atual e o tipo DESPESA (HU-18). */
public record CategoriasRequest(
        @Schema(description = "Padrão: primeiro dia do mês atual.", format = "date")
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
        @DataRn14
        LocalDate inicio,

        @Schema(description = "Padrão: último dia do mês atual. Não pode ser anterior a inicio.", format = "date")
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
        @DataRn14
        LocalDate fim,

        @Schema(defaultValue = "DESPESA")
        TipoCategoria tipo) {
}
