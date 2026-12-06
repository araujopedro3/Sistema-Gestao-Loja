package br.com.lojaderoupas.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
class AuthController {

    record LoginRequest(@NotBlank(message = "Informe o e-mail.") @Size(max = 160) String email,
                        @NotBlank(message = "Informe a senha.") @Size(max = 200) String senha) {}

    record AlterarSenhaRequest(@NotBlank(message = "Informe a senha atual.") @Size(max = 200) String senhaAtual,
                               @NotBlank @Size(min = 10, max = 64, message = "Use de 10 a 64 caracteres.") String novaSenha) {}

    record UsuarioResponse(String nome, String email) {}

    private final AutenticacaoService service;
    private final SessionAuthenticationStrategy sessoes;
    private final SecurityContextRepository contextos;
    private final SessionRegistry registro;

    AuthController(AutenticacaoService service, SessionAuthenticationStrategy sessoes, SecurityContextRepository contextos, SessionRegistry registro) {
        this.service = service;
        this.sessoes = sessoes;
        this.contextos = contextos;
        this.registro = registro;
    }

    /** Usado pelo frontend antes do login para obter o cookie XSRF-TOKEN. */
    @GetMapping("/csrf")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void csrf() {}

    @PostMapping("/login")
    UsuarioResponse login(@Valid @RequestBody LoginRequest r, HttpServletRequest req, HttpServletResponse res) {
        UsuarioAutenticado u = service.autenticar(r.email(), r.senha(), req.getRemoteAddr());
        var auth = UsernamePasswordAuthenticationToken.authenticated(u, null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));
        req.getSession(true);
        sessoes.onAuthentication(auth, req, res);
        var contexto = SecurityContextHolder.createEmptyContext();
        contexto.setAuthentication(auth);
        SecurityContextHolder.setContext(contexto);
        contextos.saveContext(contexto, req, res);
        return new UsuarioResponse(u.nome(), u.email());
    }

    @GetMapping("/me")
    UsuarioResponse me(@AuthenticationPrincipal UsuarioAutenticado u) {
        return new UsuarioResponse(u.nome(), u.email());
    }

    @PostMapping("/alterar-senha")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void alterarSenha(@Valid @RequestBody AlterarSenhaRequest r, @AuthenticationPrincipal UsuarioAutenticado u, HttpServletRequest req) {
        String atual = req.getSession().getId();
        service.alterarSenha(u.id(), atual, r.senhaAtual(), r.novaSenha());
        registro.getAllSessions(u, false).stream().filter(s -> !s.getSessionId().equals(atual)).forEach(s -> s.expireNow());
        // Renova a sessão atual: uma cópia do cookie antigo deixa de valer.
        registro.removeSessionInformation(atual);
        registro.registerNewSession(req.changeSessionId(), u);
    }
}
