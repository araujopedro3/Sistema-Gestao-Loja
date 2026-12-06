package br.com.lojaderoupas.security;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.lojaderoupas.shared.Agora;
import br.com.lojaderoupas.shared.ApiException;
import br.com.lojaderoupas.shared.auditoria.AuditoriaService;
import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

class AutenticacaoServiceTest {

    private final UsuarioRepository usuarios = mock();
    private final PasswordEncoder codificador = mock();
    private final LimitadorDeLogin limitador = mock();
    private final AuditoriaService auditoria = mock();
    private final Agora agora = mock();

    @Test
    void loginERecusadoSeASenhaMudouDuranteAVerificacao() {
        when(codificador.encode(anyString())).thenReturn("ficticio");
        when(limitador.permitir(any(), any())).thenReturn(true);
        when(usuarios.findByEmail("a@x.com")).thenReturn(Optional.of(new Usuario("A", "a@x.com", "hash-antigo", LocalDateTime.now())));
        when(codificador.matches("senha", "hash-antigo")).thenReturn(true);
        when(usuarios.registrarLogin(any(), any(), eq("hash-antigo"))).thenReturn(0); // troca de senha concorrente venceu
        var service = new AutenticacaoService(usuarios, codificador, limitador, auditoria, agora);

        assertThatThrownBy(() -> service.autenticar("a@x.com", "senha", "10.0.0.1"))
            .isInstanceOf(ApiException.class).hasMessageContaining("incorretos");
        verify(limitador, never()).teveSucesso(any(), any());
        verify(usuarios, never()).save(any());
        verify(auditoria, never()).registrarComo(anyLong(), eq("LOGIN"), any(), any(), any());
    }
}
