package br.com.lojaderoupas.produto;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.time.LocalDateTime;

@Entity
public class Produto {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String nome;
    private String descricao;
    private Long categoriaId;
    private Long marcaId;
    private boolean possuiVariacoes;
    private boolean ativo = true;
    private LocalDateTime criadoEm;
    private LocalDateTime atualizadoEm;

    protected Produto() {}

    Produto(boolean possuiVariacoes, LocalDateTime criadoEm) {
        this.possuiVariacoes = possuiVariacoes;
        this.criadoEm = criadoEm;
    }

    void atualizar(String nome, String descricao, Long categoriaId, Long marcaId, boolean ativo, LocalDateTime quando) {
        this.nome = nome;
        this.descricao = descricao;
        this.categoriaId = categoriaId;
        this.marcaId = marcaId;
        this.ativo = ativo;
        this.atualizadoEm = quando;
    }

    public Long getId() { return id; }
    public String getNome() { return nome; }
    public String getDescricao() { return descricao; }
    public Long getCategoriaId() { return categoriaId; }
    public Long getMarcaId() { return marcaId; }
    public boolean isPossuiVariacoes() { return possuiVariacoes; }
    public boolean isAtivo() { return ativo; }
}
