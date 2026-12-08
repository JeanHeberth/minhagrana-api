package com.br.minhagranaapi.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.br.minhagranaapi.auth.domain.TokenRecuperacao;
import com.br.minhagranaapi.auth.email.CorreioDeRecuperacao;
import com.br.minhagranaapi.auth.repository.RecuperacaoSenhaRepository;
import com.br.minhagranaapi.shared.erro.LinkInvalidoException;
import com.br.minhagranaapi.shared.persistencia.TransacoesMongo;
import com.br.minhagranaapi.usuario.domain.Usuario;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HexFormat;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.transaction.PlatformTransactionManager;

/** HU-06 / RN15: token de uso único, só o hash guardado, 30 minutos de validade, pedido nunca revela o e-mail. */
@ExtendWith(OutputCaptureExtension.class)
class RecuperacaoSenhaServiceTest {

    private static final Instant AGORA = Instant.parse("2026-12-08T01:00:00.123Z");
    private static final String LINK_BASE = "http://localhost:4200/redefinir-senha?token=";
    private static final ObjectId USUARIO_ID = new ObjectId("665f1c2a9b1e8a3d4c5b6a71");

    private final RecuperacaoSenhaRepository repositorio = mock(RecuperacaoSenhaRepository.class);
    private final CorreioDeRecuperacao correio = mock(CorreioDeRecuperacao.class);
    private final BCryptPasswordEncoder codificador = new BCryptPasswordEncoder(4);
    private final RecuperacaoSenhaService servico = new RecuperacaoSenhaService(repositorio, correio, codificador,
            Clock.fixed(AGORA, ZoneOffset.UTC), new TransacoesMongo(mock(PlatformTransactionManager.class)), LINK_BASE);

    private static Usuario usuario() {
        var usuario = new Usuario();
        usuario.setId(USUARIO_ID.toHexString());
        usuario.setNome("Ana");
        usuario.setEmail("ana@exemplo.com");
        return usuario;
    }

    private static String sha256(String valor) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(valor.getBytes(StandardCharsets.UTF_8)));
    }

    private String linkEnviado() {
        var link = ArgumentCaptor.forClass(String.class);
        verify(correio).enviarLink(eq("ana@exemplo.com"), eq("Ana"), link.capture());
        return link.getValue();
    }

    @Test
    void emailInexistenteNaoGeraTokenNemEnviaEmail() {
        servico.solicitar("ninguem@exemplo.com");

        verify(repositorio, never()).inserir(any());
        verifyNoInteractions(correio);
    }

    @Test
    void emailCadastradoGuardaSoOHashComValidadeDe30MinutosEEnviaOLink() throws Exception {
        when(repositorio.buscarUsuario("ana@exemplo.com")).thenReturn(usuario());

        servico.solicitar("  ANA@Exemplo.com ");

        var link = linkEnviado();
        assertThat(link).startsWith(LINK_BASE);
        var token = link.substring(LINK_BASE.length());
        assertThat(token).matches("[A-Za-z0-9_-]{43}");

        var guardado = ArgumentCaptor.forClass(TokenRecuperacao.class);
        verify(repositorio).inserir(guardado.capture());
        assertThat(guardado.getValue().usuarioId()).isEqualTo(USUARIO_ID);
        assertThat(guardado.getValue().tokenHash()).isEqualTo(sha256(token)).doesNotContain(token);
        assertThat(guardado.getValue().expiraEm()).isEqualTo(AGORA.plus(Duration.ofMinutes(30)));
        assertThat(guardado.getValue().usadoEm()).isNull();
    }

    @Test
    void cadaPedidoGeraUmTokenDiferente() {
        when(repositorio.buscarUsuario("ana@exemplo.com")).thenReturn(usuario());

        servico.solicitar("ana@exemplo.com");
        servico.solicitar("ana@exemplo.com");

        var links = ArgumentCaptor.forClass(String.class);
        verify(correio, org.mockito.Mockito.times(2)).enviarLink(anyString(), anyString(), links.capture());
        assertThat(links.getAllValues().get(0)).isNotEqualTo(links.getAllValues().get(1));
    }

    @Test
    void falhaNoEnvioDoEmailNaoRevelaDadosAoClienteNemAoLog(CapturedOutput saida) {
        when(repositorio.buscarUsuario("ana@exemplo.com")).thenReturn(usuario());
        var mensagemSmtp = "SMTP recusou ana@exemplo.com e mencionou um link confidencial";
        doThrow(new IllegalStateException(mensagemSmtp)).when(correio).enviarLink(anyString(), anyString(), anyString());

        assertThatCode(() -> servico.solicitar("ana@exemplo.com")).doesNotThrowAnyException();
        assertThat(saida).contains("Falha no envio de e-mail de recuperação")
                .doesNotContain("ana@exemplo.com", "link confidencial");
    }

    @Test
    void tokenComFormatoInvalidoDaLinkInvalido() {
        assertThatThrownBy(() -> servico.redefinir("abc", "NovaSenha123"))
                .isInstanceOf(LinkInvalidoException.class)
                .hasMessage("Link inválido ou expirado");
        verify(repositorio, never()).consumir(anyString(), any());
    }

    @Test
    void tokenExpiradoUsadoOuDesconhecidoDaLinkInvalido() {
        var token = "a".repeat(43);
        when(repositorio.consumir(anyString(), eq(AGORA))).thenReturn(null);

        assertThatThrownBy(() -> servico.redefinir(token, "NovaSenha123"))
                .isInstanceOf(LinkInvalidoException.class)
                .hasMessage("Link inválido ou expirado");
        verify(repositorio, never()).trocarSenha(any(), anyString(), any());
    }

    @Test
    void tokenValidoTrocaASenhaPorHashERevogaTodasAsSessoes() throws Exception {
        var token = "b".repeat(43);
        when(repositorio.consumir(sha256(token), AGORA)).thenReturn(
                new TokenRecuperacao(new ObjectId(), USUARIO_ID, sha256(token), AGORA.plusSeconds(60), AGORA, AGORA));

        servico.redefinir(token, "NovaSenha123");

        var hash = ArgumentCaptor.forClass(String.class);
        verify(repositorio).trocarSenha(eq(USUARIO_ID), hash.capture(), eq(AGORA));
        assertThat(hash.getValue()).isNotEqualTo("NovaSenha123");
        assertThat(codificador.matches("NovaSenha123", hash.getValue())).isTrue();
        verify(repositorio).revogarSessoesETokens(USUARIO_ID, AGORA);
    }
}
