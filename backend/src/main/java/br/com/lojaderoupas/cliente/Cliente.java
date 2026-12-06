package br.com.lojaderoupas.cliente;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
public class Cliente {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String nome;
    private String cpf;
    private String telefone;
    private String email;
    private String endereco;
    private String observacoes;
    /** Limite de fiado + crediário em aberto. Nulo = sem limite. */
    private BigDecimal limiteFiado;
    private boolean ativo = true;
    private LocalDateTime criadoEm;

    protected Cliente() {}

    Cliente(LocalDateTime criadoEm) { this.criadoEm = criadoEm; }

    void atualizar(String nome, String cpf, String telefone, String email, String endereco, String observacoes, BigDecimal limiteFiado, boolean ativo) {
        this.nome = nome;
        this.cpf = cpf;
        this.telefone = telefone;
        this.email = email;
        this.endereco = endereco;
        this.observacoes = observacoes;
        this.limiteFiado = limiteFiado;
        this.ativo = ativo;
    }

    public Long getId() { return id; }
    public String getNome() { return nome; }
    public String getCpf() { return cpf; }
    public String getTelefone() { return telefone; }
    public String getEmail() { return email; }
    public String getEndereco() { return endereco; }
    public String getObservacoes() { return observacoes; }
    public BigDecimal getLimiteFiado() { return limiteFiado; }
    public boolean isAtivo() { return ativo; }
}
