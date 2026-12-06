package br.com.lojaderoupas.produto;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Unidade vendável, com SKU e estoque próprios. O estoque só muda por EstoqueService. */
@Entity
public class VariacaoProduto {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "produto_id")
    private Produto produto;
    private String sku;
    private String tamanho;
    private String cor;
    private String modelo;
    private BigDecimal custo;
    private BigDecimal precoVenda;
    private int estoqueAtual;
    private int estoqueMinimo;
    private boolean ativo = true;
    private LocalDateTime criadoEm;

    protected VariacaoProduto() {}

    VariacaoProduto(Produto produto, LocalDateTime criadoEm) {
        this.produto = produto;
        this.criadoEm = criadoEm;
    }

    void atualizar(String sku, String tamanho, String cor, String modelo, BigDecimal custo, BigDecimal precoVenda, int estoqueMinimo, boolean ativo) {
        this.sku = sku;
        this.tamanho = tamanho;
        this.cor = cor;
        this.modelo = modelo;
        this.custo = custo;
        this.precoVenda = precoVenda;
        this.estoqueMinimo = estoqueMinimo;
        this.ativo = ativo;
    }

    /** Exige a linha bloqueada para atualização. */
    public void definirEstoque(int novoSaldo) {
        if (novoSaldo < 0) throw new IllegalArgumentException("Estoque negativo");
        this.estoqueAtual = novoSaldo;
    }

    public void definirCusto(BigDecimal custo) { this.custo = custo; }

    public String getDescricao() {
        return Stream.of(tamanho, cor, modelo).filter(s -> !s.isEmpty()).collect(Collectors.joining(" / "));
    }

    public boolean isVendavel() { return ativo && produto.isAtivo(); }

    public Long getId() { return id; }
    public Produto getProduto() { return produto; }
    public String getSku() { return sku; }
    public String getTamanho() { return tamanho; }
    public String getCor() { return cor; }
    public String getModelo() { return modelo; }
    public BigDecimal getCusto() { return custo; }
    public BigDecimal getPrecoVenda() { return precoVenda; }
    public int getEstoqueAtual() { return estoqueAtual; }
    public int getEstoqueMinimo() { return estoqueMinimo; }
    public boolean isAtivo() { return ativo; }
}
