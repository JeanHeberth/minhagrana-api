package com.br.minhagranaapi.auth.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.br.minhagranaapi.auth.service.CadastroService;
import com.br.minhagranaapi.auth.service.NovoUsuario;
import com.br.minhagranaapi.shared.config.WebConfig;
import com.br.minhagranaapi.shared.erro.ManipuladorGlobalDeErros;
import com.br.minhagranaapi.usuario.domain.Usuario;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** O caminho do controller e o prefixo da API vêm do application.yaml (minhagrana.api.*), não do código. */
@AutoConfigureMockMvc(addFilters = false)
@WebMvcTest(controllers = AuthController.class)
@Import({ManipuladorGlobalDeErros.class, WebConfig.class})
@TestPropertySource(properties = {
        "minhagrana.api.prefixo=/api/v9",
        "minhagrana.api.rotas.auth=/autenticacao",
        "minhagrana.api.rotas.usuarios=/contas-de-usuario"})
class RotasDoAuthNoYamlTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CadastroService cadastro;

    @Test
    void usaOsCaminhosConfigurados() throws Exception {
        var usuario = new Usuario();
        usuario.setId("665f1c2a9b1e8a3d4c5b6a71");
        when(cadastro.cadastrar(any(NovoUsuario.class))).thenReturn(usuario);

        mvc.perform(post("/api/v9/autenticacao/cadastro").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"Ana\",\"email\":\"ana@exemplo.com\",\"senha\":\"Senha123\"}"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "http://localhost/api/v9/contas-de-usuario/me"));
    }
}
