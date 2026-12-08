package com.br.minhagranaapi.auth.api;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.br.minhagranaapi.auth.service.CadastroService;
import com.br.minhagranaapi.auth.service.NovoUsuario;
import com.br.minhagranaapi.shared.config.WebConfig;
import com.br.minhagranaapi.shared.erro.ConflitoException;
import com.br.minhagranaapi.shared.erro.ManipuladorGlobalDeErros;
import com.br.minhagranaapi.usuario.domain.Usuario;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** Critérios de aceite da HU-04 na fronteira HTTP: POST /api/v1/auth/cadastro. */
@AutoConfigureMockMvc(addFilters = false)
@WebMvcTest(controllers = AuthController.class)
@Import({ManipuladorGlobalDeErros.class, WebConfig.class})
class AuthControllerTest {

    private static final String URL = "/api/v1/auth/cadastro";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CadastroService cadastro;

    private static String corpo(String nome, String email, String senha) {
        return """
                {"nome":%s,"email":%s,"senha":%s}
                """.formatted(json(nome), json(email), json(senha));
    }

    private static String json(String valor) {
        return valor == null ? "null" : "\"" + valor + "\"";
    }

    private static Usuario usuarioCriado() {
        var usuario = new Usuario();
        usuario.setId("665f1c2a9b1e8a3d4c5b6a71");
        usuario.setNome("Usuário Teste");
        usuario.setEmail("qa1@minhagrana.test");
        usuario.setSenhaHash("$2a$12$hashQueNuncaPodeSair");
        usuario.setCriadoEm(Instant.parse("2026-12-07T21:00:00.123Z"));
        usuario.setAtualizadoEm(Instant.parse("2026-12-07T21:00:00.123Z"));
        return usuario;
    }

    @Test
    void cadastroValidoResponde201ComLocationESemSenha() throws Exception {
        when(cadastro.cadastrar(any(NovoUsuario.class))).thenReturn(usuarioCriado());

        mvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON)
                        .content(corpo("Usuário Teste", "qa1@minhagrana.test", "Senha123")))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "http://localhost/api/v1/usuarios/me"))
                .andExpect(jsonPath("$.id").value("665f1c2a9b1e8a3d4c5b6a71"))
                .andExpect(jsonPath("$.nome").value("Usuário Teste"))
                .andExpect(jsonPath("$.email").value("qa1@minhagrana.test"))
                .andExpect(jsonPath("$.criadoEm").value("2026-12-07T21:00:00.123Z"))
                .andExpect(jsonPath("$.senha").doesNotExist())
                .andExpect(jsonPath("$.senhaHash").doesNotExist())
                .andExpect(content().string(not(containsString("$2a$"))));
    }

    /** MG-95: senha vazia (ou curta) violava @Size e @Pattern e o erro saía duplicado. */
    @ParameterizedTest
    @ValueSource(strings = {"", "abc", "Senha12"})
    void senhaInvalidaGeraUmUnicoErroNoCampoSenha(String senha) throws Exception {
        mvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON)
                        .content(corpo("Usuário QA", "qa-bugsenha01@minhagrana.test", senha)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros.length()").value(1))
                .andExpect(jsonPath("$.erros[0].campo").value("senha"))
                .andExpect(jsonPath("$.erros[0].mensagem")
                        .value("deve ter de 8 a 64 caracteres, com ao menos uma letra e um número"));
        verify(cadastro, never()).cadastrar(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"Senha12", "somenteletras", "1234567890", "Senha123Senha123Senha123Senha123Senha123Senha123Senha123Senha1234"})
    void senhaForaDaRn02Responde400NoCampoSenha(String senha) throws Exception {
        mvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON)
                        .content(corpo("Usuário Teste", "qa1@minhagrana.test", senha)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.type").value("https://minhagrana.dev/erros/dados-inválidos"))
                .andExpect(jsonPath("$.erros[*].campo").value(hasItem("senha")))
                .andExpect(jsonPath("$.erros[?(@.campo == 'senha')].mensagem")
                        .value(hasItem("deve ter de 8 a 64 caracteres, com ao menos uma letra e um número")))
                .andExpect(content().string(not(containsString(senha))));
        verify(cadastro, never()).cadastrar(any());
    }

    @Test
    void camposObrigatoriosResponde400() throws Exception {
        mvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(corpo(null, null, null)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros[*].campo").value(hasItem("nome")))
                .andExpect(jsonPath("$.erros[*].campo").value(hasItem("email")))
                .andExpect(jsonPath("$.erros[*].campo").value(hasItem("senha")));
    }

    @Test
    void emailInvalidoResponde400() throws Exception {
        mvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON)
                        .content(corpo("Usuário Teste", "nao-e-email", "Senha123")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros[?(@.campo == 'email')].mensagem").value(hasItem("deve ser um e-mail válido")));
    }

    @Test
    void nomeCurtoDemaisResponde400() throws Exception {
        mvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON)
                        .content(corpo("A", "qa1@minhagrana.test", "Senha123")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros[?(@.campo == 'nome')].mensagem").value(hasItem("deve ter de 2 a 100 caracteres")));
    }

    @Test
    void emailDuplicadoResponde409() throws Exception {
        when(cadastro.cadastrar(any(NovoUsuario.class))).thenThrow(new ConflitoException("E-mail já cadastrado"));

        mvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON)
                        .content(corpo("Usuário Teste", "QA1@minhagrana.test", "Senha123")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value("https://minhagrana.dev/erros/conflito"))
                .andExpect(jsonPath("$.detail").value("E-mail já cadastrado"));
    }
}
