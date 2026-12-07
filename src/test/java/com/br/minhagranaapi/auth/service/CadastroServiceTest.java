package com.br.minhagranaapi.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.br.minhagranaapi.shared.erro.ConflitoException;
import com.br.minhagranaapi.usuario.domain.Usuario;
import com.br.minhagranaapi.usuario.repository.UsuarioRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

/** Regras do cadastro (HU-04): RN01 e-mail único em minúsculas, RNF01 senha só como hash. */
class CadastroServiceTest {

    private static final Instant AGORA = Instant.parse("2026-12-07T21:00:00.123456Z");

    private final UsuarioRepository repositorio = mock(UsuarioRepository.class);
    private final BCryptPasswordEncoder codificador = new BCryptPasswordEncoder(4);
    private final CadastroService servico = new CadastroService(repositorio, codificador,
            Clock.fixed(AGORA, ZoneOffset.UTC));

    private void salvarDevolveOProprioUsuario() {
        when(repositorio.insert(any(Usuario.class))).thenAnswer(chamada -> {
            Usuario usuario = chamada.getArgument(0);
            usuario.setId("665f1c2a9b1e8a3d4c5b6a71");
            return usuario;
        });
    }

    @Test
    void gravaEmailEmMinusculasESemEspacos() {
        salvarDevolveOProprioUsuario();

        var usuario = servico.cadastrar(new NovoUsuario("Ana", "  Ana.Souza@Exemplo.COM ", "Senha123"));

        assertThat(usuario.getEmail()).isEqualTo("ana.souza@exemplo.com");
    }

    @Test
    void guardaSoOHashDaSenha() {
        salvarDevolveOProprioUsuario();

        var usuario = servico.cadastrar(new NovoUsuario("Ana", "ana@exemplo.com", "Senha123"));

        assertThat(usuario.getSenhaHash()).isNotEqualTo("Senha123").startsWith("$2a$");
        assertThat(codificador.matches("Senha123", usuario.getSenhaHash())).isTrue();
    }

    @Test
    void preencheDadosIniciais() {
        salvarDevolveOProprioUsuario();

        var usuario = servico.cadastrar(new NovoUsuario("  Ana Souza ", "ana@exemplo.com", "Senha123"));

        assertThat(usuario.getId()).isEqualTo("665f1c2a9b1e8a3d4c5b6a71");
        assertThat(usuario.getNome()).isEqualTo("Ana Souza");
        assertThat(usuario.getTentativasLogin()).isZero();
        assertThat(usuario.getBloqueadoAte()).isNull();
        assertThat(usuario.getCriadoEm()).isEqualTo(Instant.parse("2026-12-07T21:00:00.123Z"));
        assertThat(usuario.getAtualizadoEm()).isEqualTo(usuario.getCriadoEm());
    }

    @Test
    void emailJaCadastradoSemDiferenciarMaiusculasDa409() {
        when(repositorio.existsByEmail("ana@exemplo.com")).thenReturn(true);

        assertThatThrownBy(() -> servico.cadastrar(new NovoUsuario("Ana", "ANA@exemplo.com", "Senha123")))
                .isInstanceOf(ConflitoException.class)
                .hasMessage("E-mail já cadastrado");
        verify(repositorio, never()).insert(any(Usuario.class));
    }

    @Test
    void cadastroSimultaneoBarradoPeloIndiceUnicoTambemDa409() {
        when(repositorio.insert(any(Usuario.class))).thenThrow(new DuplicateKeyException("E11000"));

        assertThatThrownBy(() -> servico.cadastrar(new NovoUsuario("Ana", "ana@exemplo.com", "Senha123")))
                .isInstanceOf(ConflitoException.class)
                .hasMessage("E-mail já cadastrado");
    }
}
