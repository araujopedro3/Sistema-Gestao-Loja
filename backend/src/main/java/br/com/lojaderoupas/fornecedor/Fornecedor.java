package br.com.lojaderoupas.fornecedor;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.time.LocalDateTime;

@Entity
class Fornecedor {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String nome;
    private String documento;
    private String telefone;
    private String email;
    private String observacoes;
    private boolean ativo = true;
    private LocalDateTime criadoEm;

    protected Fornecedor() {}

    Fornecedor(LocalDateTime criadoEm) { this.criadoEm = criadoEm; }

    void atualizar(String nome, String documento, String telefone, String email, String observacoes, boolean ativo) {
        this.nome = nome;
        this.documento = documento;
        this.telefone = telefone;
        this.email = email;
        this.observacoes = observacoes;
        this.ativo = ativo;
    }

    Long getId() { return id; }
    String getNome() { return nome; }
    String getDocumento() { return documento; }
    String getTelefone() { return telefone; }
    String getEmail() { return email; }
    String getObservacoes() { return observacoes; }
    boolean isAtivo() { return ativo; }
}
