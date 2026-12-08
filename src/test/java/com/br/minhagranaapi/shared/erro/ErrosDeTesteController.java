package com.br.minhagranaapi.shared.erro;

import io.swagger.v3.oas.annotations.Hidden;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Controller só de teste para provocar cada tipo de erro. Fica fora do OpenAPI gerado (não faz parte do contrato). */
@Hidden
@RestController
@RequestMapping("/teste-erros")
class ErrosDeTesteController {

    record Entrada(@NotBlank(message = "é obrigatório") String descricao,
                   @Positive(message = "deve ser maior que zero") BigDecimal valor) {
    }

    @PostMapping("/validacao")
    Entrada validar(@Valid @RequestBody Entrada entrada) {
        return entrada;
    }

    @GetMapping("/nao-encontrado")
    void naoEncontrado() {
        throw new RecursoNaoEncontradoException("Conta não encontrada.");
    }

    @GetMapping("/conflito")
    void conflito() {
        throw new ConflitoException("A conta tem lançamentos e só pode ser arquivada.");
    }

    @GetMapping("/regra-de-negocio")
    void regraDeNegocio() {
        throw new RegraDeNegocioException("O tipo da categoria deve ser igual ao do lançamento.");
    }

    @GetMapping("/falha")
    void falha() {
        throw new IllegalStateException("detalhe interno que não pode vazar");
    }
}
