package com.br.minhagranaapi.lancamento.api;

import com.br.minhagranaapi.lancamento.domain.Ordenacao;
import com.br.minhagranaapi.lancamento.domain.TipoLancamento;
import com.br.minhagranaapi.lancamento.service.FiltroDeLancamentos;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;

/** Parâmetros de consulta de GET /lancamentos (contrato). Nulos usam o padrão da HU-11. */
public record ListagemRequest(
        @Schema(description = "Padrão: primeiro dia do mês atual.", format = "date")
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
        LocalDate inicio,

        @Schema(description = "Padrão: último dia do mês atual. Não pode ser anterior a inicio.", format = "date")
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
        LocalDate fim,

        @Schema(pattern = LancamentoRequest.OBJECT_ID)
        @Pattern(regexp = LancamentoRequest.OBJECT_ID, message = "deve ser um id válido")
        String contaId,

        @Schema(pattern = LancamentoRequest.OBJECT_ID)
        @Pattern(regexp = LancamentoRequest.OBJECT_ID, message = "deve ser um id válido")
        String categoriaId,

        TipoLancamento tipo,

        Boolean pago,

        @Schema(description = "Trecho da descrição, sem diferenciar maiúsculas.", maxLength = 60)
        @Size(max = 60, message = "deve ter no máximo 60 caracteres")
        String busca,

        @Schema(minimum = "0", defaultValue = "0")
        @Min(value = 0, message = "deve ser maior ou igual a 0")
        Integer page,

        @Schema(minimum = "1", maximum = "100", defaultValue = "20")
        @Min(value = 1, message = "deve estar entre 1 e 100")
        @Max(value = 100, message = "deve estar entre 1 e 100")
        Integer size,

        @Schema(description = "Campo e direção, como data,desc.", defaultValue = "data,desc",
                allowableValues = {"data,desc", "data,asc", "valor,desc", "valor,asc", "descricao,asc"})
        @Pattern(regexp = "data,desc|data,asc|valor,desc|valor,asc|descricao,asc",
                message = "deve ser data,desc, data,asc, valor,desc, valor,asc ou descricao,asc")
        String sort) {

    FiltroDeLancamentos paraFiltro() {
        return new FiltroDeLancamentos(inicio, fim, contaId, categoriaId, tipo, pago, busca);
    }

    int pagina() {
        return page == null ? 0 : page;
    }

    int tamanho() {
        return size == null ? 20 : size;
    }

    Ordenacao ordenacao() {
        return sort == null ? Ordenacao.DATA_DESC : Ordenacao.de(sort).orElseThrow();
    }
}
