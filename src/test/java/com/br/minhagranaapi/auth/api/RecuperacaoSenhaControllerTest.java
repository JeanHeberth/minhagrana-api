package com.br.minhagranaapi.auth.api;

import static org.hamcrest.Matchers.hasItem;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.br.minhagranaapi.auth.service.RecuperacaoSenhaService;
import com.br.minhagranaapi.shared.config.WebConfig;
import com.br.minhagranaapi.shared.erro.LinkInvalidoException;
import com.br.minhagranaapi.shared.erro.ManipuladorGlobalDeErros;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** Critérios de aceite da HU-06 na fronteira HTTP. */
@WebMvcTest(controllers = RecuperacaoSenhaController.class)
@Import({ManipuladorGlobalDeErros.class, WebConfig.class})
class RecuperacaoSenhaControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private RecuperacaoSenhaService recuperacao;

    @Test
    void pedidoDeRecuperacaoSempreResponde202SemCorpo() throws Exception {
        mvc.perform(post("/api/v1/auth/recuperar-senha").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"qualquer@exemplo.com\"}"))
                .andExpect(status().isAccepted())
                .andExpect(content().string(""));
        verify(recuperacao).solicitar("qualquer@exemplo.com");
    }

    @Test
    void pedidoComEmailInvalidoResponde400() throws Exception {
        mvc.perform(post("/api/v1/auth/recuperar-senha").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"nao-e-email\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros[*].campo").value(hasItem("email")));
        verify(recuperacao, never()).solicitar(anyString());
    }

    @Test
    void redefinicaoValidaResponde204() throws Exception {
        mvc.perform(post("/api/v1/auth/redefinir-senha").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"tok\",\"novaSenha\":\"NovaSenha123\"}"))
                .andExpect(status().isNoContent());
        verify(recuperacao).redefinir("tok", "NovaSenha123");
    }

    @Test
    void senhaCurtaESemNumeroGeraUmUnicoErroNoCampoNovaSenha() throws Exception {
        mvc.perform(post("/api/v1/auth/redefinir-senha").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"tok\",\"novaSenha\":\"fraca\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros.length()").value(1))
                .andExpect(jsonPath("$.erros[0].campo").value("novaSenha"));
    }

    @Test
    void novaSenhaForaDaRn02Responde400NoCampoNovaSenha() throws Exception {
        mvc.perform(post("/api/v1/auth/redefinir-senha").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"tok\",\"novaSenha\":\"semnumero\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros[*].campo").value(hasItem("novaSenha")));
        verify(recuperacao, never()).redefinir(anyString(), anyString());
    }

    @Test
    void linkInvalidoOuExpiradoResponde400ComMensagemDoContrato() throws Exception {
        doThrow(new LinkInvalidoException()).when(recuperacao).redefinir(anyString(), anyString());

        mvc.perform(post("/api/v1/auth/redefinir-senha").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"tok\",\"novaSenha\":\"NovaSenha123\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.type").value("https://minhagrana.dev/erros/dados-inválidos"))
                .andExpect(jsonPath("$.detail").value("Link inválido ou expirado"));
    }
}
