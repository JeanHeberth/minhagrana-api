package com.br.minhagranaapi.lancamento.api;

import com.br.minhagranaapi.lancamento.service.NovoLancamento;
import com.br.minhagranaapi.shared.validacao.DataRn14;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

/** Corpo do POST /lancamentos (LancamentoRequest no contrato). */
public record LancamentoRequest(
        @Schema(example = "DESPESA")
        @NotNull(message = "é obrigatório")
        TipoDoNovoLancamento tipo,

        @Schema(example = "Mercado do mês", minLength = 1, maxLength = 120)
        @NotBlank(message = "é obrigatório")
        @Size(max = 120, message = "deve ter no máximo 120 caracteres")
        String descricao,

        @Schema(example = "452.37", description = "Valor em reais, maior que zero e com no máximo 2 casas (RN03).")
        @NotNull(message = "é obrigatório")
        @DecimalMin(value = "0", inclusive = false, message = "deve ser maior que zero")
        @Digits(integer = 9, fraction = 2, message = "deve ter no máximo 2 casas decimais e ser até 999.999.999,99")
        BigDecimal valor,

        @Schema(example = "2027-01-10", description = "Data AAAA-MM-DD entre 2000-01-01 e hoje + 5 anos (RN14).")
        @NotNull(message = "é obrigatório")
        @DataRn14
        LocalDate data,

        @Schema(example = "665f1c2a9b1e8a3d4c5b6a10", pattern = OBJECT_ID)
        @NotNull(message = "é obrigatório")
        @Pattern(regexp = OBJECT_ID, message = "deve ser um id válido")
        String contaId,

        @Schema(example = "665f1c2a9b1e8a3d4c5b6a20", pattern = OBJECT_ID,
                description = "Tipo da categoria igual ao do lançamento (RN09).")
        @NotNull(message = "é obrigatório")
        @Pattern(regexp = OBJECT_ID, message = "deve ser um id válido")
        String categoriaId,

        @Schema(defaultValue = "true", description = "Pendente (false) não altera o saldo.")
        Boolean pago,

        @Schema(maxLength = 500, nullable = true)
        @Size(max = 500, message = "deve ter no máximo 500 caracteres")
        String observacao,

        @Schema(minimum = "2", maximum = "48", description = "Só na criação. Gera N lançamentos mensais (RN11).")
        @Min(value = 2, message = "deve estar entre 2 e 48")
        @Max(value = 48, message = "deve estar entre 2 e 48")
        Integer parcelas) {

    static final String OBJECT_ID = "^[0-9a-f]{24}$";

    NovoLancamento paraNovoLancamento() {
        return new NovoLancamento(tipo.tipo(), descricao, valor, data, contaId, categoriaId,
                pago == null || pago, observacao, parcelas);
    }
}
