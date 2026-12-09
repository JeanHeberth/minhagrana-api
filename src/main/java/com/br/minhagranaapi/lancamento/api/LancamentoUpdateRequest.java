package com.br.minhagranaapi.lancamento.api;

import com.br.minhagranaapi.lancamento.service.EdicaoDeLancamento;
import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Corpo do PUT /lancamentos/{id} (LancamentoUpdateRequest no contrato). O tipo não muda na edição.
 *
 * <p>É classe, e não record, para separar observação ausente de observação nula: o Jackson só chama o setter quando
 * o campo vem no JSON, inclusive com null (decisão D4 do MG-65).
 */
public class LancamentoUpdateRequest {

    @JsonProperty
    @Schema(example = "Mercado do mês", minLength = 1, maxLength = 120)
    @DescricaoDoLancamento
    private String descricao;

    @JsonProperty
    @Schema(example = "452.37")
    @ValorRn03
    private BigDecimal valor;

    @JsonProperty
    @Schema(example = "2027-01-10")
    @DataDoLancamento
    private LocalDate data;

    @JsonProperty
    @Schema(pattern = LancamentoRequest.OBJECT_ID)
    @IdObrigatorio
    private String contaId;

    @JsonProperty
    @Schema(pattern = LancamentoRequest.OBJECT_ID)
    @IdObrigatorio
    private String categoriaId;

    @JsonProperty
    @Schema(description = "Ausente mantém o valor atual (decisão D4 do MG-65).")
    private Boolean pago;

    @Size(max = 500, message = "deve ter no máximo 500 caracteres")
    private String observacao;

    private boolean observacaoInformada;

    /** Chamado só quando o campo vem no JSON, inclusive com null. */
    @JsonProperty("observacao")
    @Schema(description = "Ausente mantém o valor atual; null limpa o campo (decisão D4 do MG-65).", maxLength = 500,
            nullable = true)
    void informarObservacao(String observacao) {
        this.observacao = observacao;
        this.observacaoInformada = true;
    }

    EdicaoDeLancamento paraEdicao() {
        return new EdicaoDeLancamento(descricao, valor, data, contaId, categoriaId, pago, observacaoInformada,
                observacao);
    }
}
