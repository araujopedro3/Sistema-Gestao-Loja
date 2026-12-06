package br.com.lojaderoupas.security;

import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

@Component
public class UsuarioAtual {

    public Long idOuNulo() {
        var a = SecurityContextHolder.getContext().getAuthentication();
        return a != null && a.getPrincipal() instanceof UsuarioAutenticado u ? u.id() : null;
    }

    public long id() {
        Long id = idOuNulo();
        if (id == null) throw new IllegalStateException("Operação exige usuário autenticado");
        return id;
    }
}
