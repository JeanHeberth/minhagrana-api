package com.br.minhagranaapi.lancamento.api;

import com.br.minhagranaapi.shared.validacao.DataRn14;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;

/** Corpo opcional do PATCH /lancamentos/{id}/pagar (PagarRequest no contrato). */
public record PagarRequest(
        @Schema(example = "2027-01-10", description = "Data do pagamento. Padrão: data do lançamento.")
        @DataRn14
        LocalDate data) {
}
