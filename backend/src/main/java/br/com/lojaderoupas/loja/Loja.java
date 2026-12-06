package br.com.lojaderoupas.loja;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import java.time.LocalDateTime;

@Entity
class Loja {
    static final long ID = 1L;

    @Id
    private Long id;
    private String nome;
    private String documento;
    private String telefone;
    private String email;
    private String endereco;
    private int estoqueMinimoPadrao;
    private LocalDateTime atualizadoEm;

    protected Loja() {}

    void atualizar(String nome, String documento, String telefone, String email, String endereco, int estoqueMinimoPadrao, LocalDateTime quando) {
        this.nome = nome;
        this.documento = documento;
        this.telefone = telefone;
        this.email = email;
        this.endereco = endereco;
        this.estoqueMinimoPadrao = estoqueMinimoPadrao;
        this.atualizadoEm = quando;
    }

    String getNome() { return nome; }
    String getDocumento() { return documento; }
    String getTelefone() { return telefone; }
    String getEmail() { return email; }
    String getEndereco() { return endereco; }
    int getEstoqueMinimoPadrao() { return estoqueMinimoPadrao; }
}
