package br.com.lojaderoupas.venda;

import br.com.lojaderoupas.produto.VariacaoProduto;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.math.BigDecimal;

/** Fotografia imutável do produto no momento da venda. */
@Entity
class ItemVenda {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long vendaId;
    private Long variacaoId;
    private String produtoNome;
    private String variacaoDescricao;
    private String sku;
    private int quantidade;
    private BigDecimal precoUnitario;
    private BigDecimal precoTabela;
    private BigDecimal custoUnitario;
    private BigDecimal desconto;
    private BigDecimal total;

    protected ItemVenda() {}

    /** precoInformado nulo ou igual ao de tabela = preço de tabela; diferente = preço alterado no caixa (guarda o de tabela). */
    ItemVenda(VariacaoProduto v, int quantidade, BigDecimal desconto, BigDecimal precoInformado) {
        this.variacaoId = v.getId();
        this.produtoNome = v.getProduto().getNome();
        this.variacaoDescricao = v.getDescricao();
        this.sku = v.getSku();
        this.quantidade = quantidade;
        boolean alterado = precoInformado != null && precoInformado.compareTo(v.getPrecoVenda()) != 0;
        this.precoUnitario = alterado ? precoInformado : v.getPrecoVenda();
        this.precoTabela = alterado ? v.getPrecoVenda() : null;
        this.custoUnitario = v.getCusto();
        this.desconto = desconto;
        this.total = precoUnitario.multiply(BigDecimal.valueOf(quantidade)).subtract(desconto);
    }

    void vincular(long vendaId) { this.vendaId = vendaId; }

    BigDecimal custoTotal() { return custoUnitario.multiply(BigDecimal.valueOf(quantidade)); }
    Long getId() { return id; }
    Long getVariacaoId() { return variacaoId; }
    int getQuantidade() { return quantidade; }
    BigDecimal getTotal() { return total; }
    String getProdutoNome() { return produtoNome; }
    boolean isPrecoAlterado() { return precoTabela != null; }
    BigDecimal getPrecoUnitario() { return precoUnitario; }
    BigDecimal getPrecoTabela() { return precoTabela; }
}
