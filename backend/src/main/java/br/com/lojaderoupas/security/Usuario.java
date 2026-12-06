package br.com.lojaderoupas.security;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.time.LocalDateTime;
import org.hibernate.annotations.DynamicUpdate;

@Entity
@DynamicUpdate
class Usuario {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String nome;
    private String email;
    private String senhaHash;
    private boolean ativo = true;
    private LocalDateTime ultimoLoginEm;
    private LocalDateTime criadoEm;

    protected Usuario() {}

    Usuario(String nome, String email, String senhaHash, LocalDateTime criadoEm) {
        this.nome = nome;
        this.email = email;
        this.senhaHash = senhaHash;
        this.criadoEm = criadoEm;
    }

    Long getId() { return id; }
    String getNome() { return nome; }
    String getEmail() { return email; }
    String getSenhaHash() { return senhaHash; }
    boolean isAtivo() { return ativo; }
    void setSenhaHash(String senhaHash) { this.senhaHash = senhaHash; }
}
