package com.br.minhagranaapi.relatorio.api;

import com.br.minhagranaapi.shared.validacao.DataRn14;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;

/** Período de GET /relatorios/lancamentos.csv. Nulos usam o mês atual (HU-18); datas seguem a RN14. */
public record PeriodoRequest(
        @Schema(description = "Padrão: primeiro dia do mês atual.", format = "date")
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
        @DataRn14
        LocalDate inicio,

        @Schema(description = "Padrão: último dia do mês atual. Não pode ser anterior a inicio.", format = "date")
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
        @DataRn14
        LocalDate fim) {
}
