package com.br.minhagranaapi.shared.erro;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.br.minhagranaapi.shared.config.WebConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Critério de aceite da HU-01: todo erro segue Problem Details (RFC 9457) com os tipos do contrato.
 */
@AutoConfigureMockMvc(addFilters = false)
@WebMvcTest(controllers = ErrosDeTesteController.class)
@Import({ManipuladorGlobalDeErros.class, WebConfig.class})
class ManipuladorGlobalDeErrosTest {

    private static final MediaType PROBLEM_JSON = MediaType.APPLICATION_PROBLEM_JSON;

    @Autowired
    private MockMvc mvc;

    @Test
    void validacaoResponde400ComListaDeCampos() throws Exception {
        mvc.perform(post("/api/v1/teste-erros/validacao")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"descricao\":\"\",\"valor\":-1}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("https://minhagrana.dev/erros/dados-inválidos"))
                .andExpect(jsonPath("$.title").value("Dados inválidos"))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.detail").value("Um ou mais campos estão inválidos."))
                .andExpect(jsonPath("$.instance").value("/api/v1/teste-erros/validacao"))
                .andExpect(jsonPath("$.erros[*].campo").value(containsInAnyOrder("descricao", "valor")))
                .andExpect(jsonPath("$.erros[*].mensagem")
                        .value(containsInAnyOrder("é obrigatório", "deve ser maior que zero")));
    }

    @Test
    void jsonMalformadoResponde400() throws Exception {
        mvc.perform(post("/api/v1/teste-erros/validacao")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{nao e json"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("https://minhagrana.dev/erros/dados-inválidos"))
                .andExpect(jsonPath("$.title").value("Dados inválidos"))
                .andExpect(jsonPath("$.detail").value("O corpo da requisição não é um JSON válido."));
    }

    @Test
    void valorDeTipoErradoResponde400IndicandoOCampo() throws Exception {
        mvc.perform(post("/api/v1/teste-erros/validacao")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"descricao\":\"ok\",\"valor\":\"dez\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("https://minhagrana.dev/erros/dados-inválidos"))
                .andExpect(jsonPath("$.detail").value("Um ou mais campos estão inválidos."))
                .andExpect(jsonPath("$.erros[0].campo").value("valor"))
                .andExpect(jsonPath("$.erros[0].mensagem").value("tem tipo ou valor inválido"));
    }

    @Test
    void recursoNaoEncontradoResponde404() throws Exception {
        mvc.perform(get("/api/v1/teste-erros/nao-encontrado"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("https://minhagrana.dev/erros/não-encontrado"))
                .andExpect(jsonPath("$.title").value("Não encontrado"))
                .andExpect(jsonPath("$.detail").value("Conta não encontrada."));
    }

    @Test
    void rotaInexistenteResponde404NoMesmoFormato() throws Exception {
        mvc.perform(get("/api/v1/nao-existe"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("https://minhagrana.dev/erros/não-encontrado"))
                .andExpect(jsonPath("$.title").value("Não encontrado"));
    }

    @Test
    void conflitoResponde409() throws Exception {
        mvc.perform(get("/api/v1/teste-erros/conflito"))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("https://minhagrana.dev/erros/conflito"))
                .andExpect(jsonPath("$.title").value("Conflito"))
                .andExpect(jsonPath("$.detail").value("A conta tem lançamentos e só pode ser arquivada."));
    }

    @Test
    void regraDeNegocioResponde422() throws Exception {
        mvc.perform(get("/api/v1/teste-erros/regra-de-negocio"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("https://minhagrana.dev/erros/regra-de-negócio"))
                .andExpect(jsonPath("$.title").value("Regra de negócio"));
    }

    @Test
    void erroInesperadoResponde500SemVazarDetalhes() throws Exception {
        mvc.perform(get("/api/v1/teste-erros/falha"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("https://minhagrana.dev/erros/erro-interno"))
                .andExpect(jsonPath("$.title").value("Erro interno"))
                .andExpect(jsonPath("$.detail").value("Ocorreu um erro inesperado. Tente novamente mais tarde."))
                .andExpect(content().string(not(containsString("detalhe interno"))));
    }

    @Test
    void endpointsDaApiFicamSobPrefixoApiV1() throws Exception {
        mvc.perform(get("/teste-erros/conflito"))
                .andExpect(status().isNotFound());
    }
}
