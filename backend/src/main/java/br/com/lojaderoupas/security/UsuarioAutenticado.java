package br.com.lojaderoupas.security;

import java.io.Serializable;
import java.security.Principal;

public record UsuarioAutenticado(Long id, String email, String nome) implements Principal, Serializable {
    @Override
    public String getName() { return email; }
}
