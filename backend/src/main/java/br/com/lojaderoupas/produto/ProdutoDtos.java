package br.com.lojaderoupas.produto;

import br.com.lojaderoupas.shared.Dinheiro;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

public final class ProdutoDtos {

    private ProdutoDtos() {}

    public record NovaVariacao(
        @Size(max = 60, message = "Use até 60 caracteres.") String sku,
        @Size(max = 30, message = "Use até 30 caracteres.") String tamanho,
        @Size(max = 40, message = "Use até 40 caracteres.") String cor,
        @Size(max = 60, message = "Use até 60 caracteres.") String modelo,
        @NotNull(message = "Informe o custo.") @Dinheiro BigDecimal custo,
        @NotNull(message = "Informe o preço.") @Dinheiro BigDecimal precoVenda,
        @Min(value = 0, message = "Não pode ser negativo.") @Max(100000) Integer estoqueMinimo,
        @Min(value = 0, message = "Não pode ser negativo.") @Max(100000) Integer estoqueInicial) {}

    public record NovoProduto(
        @NotBlank(message = "Informe o nome do produto.") @Size(max = 160, message = "Use até 160 caracteres.") String nome,
        @Size(max = 2000, message = "Use até 2000 caracteres.") String descricao,
        Long categoriaId,
        Long marcaId,
        @NotNull(message = "Informe se o produto possui variações.") Boolean possuiVariacoes,
        @NotEmpty(message = "Informe ao menos uma variação.") @Size(max = 200, message = "Máximo de 200 variações por cadastro.") List<@Valid @NotNull NovaVariacao> variacoes) {}

    public record EditarProduto(
        @NotBlank(message = "Informe o nome do produto.") @Size(max = 160, message = "Use até 160 caracteres.") String nome,
        @Size(max = 2000, message = "Use até 2000 caracteres.") String descricao,
        Long categoriaId,
        Long marcaId,
        @NotNull(message = "Informe a situação.") Boolean ativo) {}

    public record EditarVariacao(
        @NotBlank(message = "Informe o SKU.") @Size(max = 60, message = "Use até 60 caracteres.") String sku,
        @Size(max = 30, message = "Use até 30 caracteres.") String tamanho,
        @Size(max = 40, message = "Use até 40 caracteres.") String cor,
        @Size(max = 60, message = "Use até 60 caracteres.") String modelo,
        @NotNull(message = "Informe o custo.") @Dinheiro BigDecimal custo,
        @NotNull(message = "Informe o preço.") @Dinheiro BigDecimal precoVenda,
        @NotNull(message = "Informe o estoque mínimo.") @Min(value = 0, message = "Não pode ser negativo.") @Max(100000) Integer estoqueMinimo,
        @NotNull(message = "Informe a situação.") Boolean ativo) {}

    public record VariacaoResponse(long id, String sku, String tamanho, String cor, String modelo, String descricao, BigDecimal custo,
                                   BigDecimal precoVenda, int estoqueAtual, int estoqueMinimo, boolean ativo) {
        static VariacaoResponse de(VariacaoProduto v) {
            return new VariacaoResponse(v.getId(), v.getSku(), v.getTamanho(), v.getCor(), v.getModelo(), v.getDescricao(), v.getCusto(),
                v.getPrecoVenda(), v.getEstoqueAtual(), v.getEstoqueMinimo(), v.isAtivo());
        }
    }

    public record ImagemResponse(long id, String url, boolean principal) {}

    public record ProdutoResponse(long id, String nome, String descricao, Long categoriaId, Long marcaId, boolean possuiVariacoes, boolean ativo,
                                  List<VariacaoResponse> variacoes, List<ImagemResponse> imagens) {}

    public record ProdutoResumo(long id, String nome, String categoria, String marca, boolean possuiVariacoes, boolean ativo, long variacoes,
                                long estoqueTotal, BigDecimal precoMinimo, BigDecimal precoMaximo, long variacoesBaixas, String imagem,
                                BigDecimal valorEstoque, BigDecimal lucroPotencial) {}

    public record VariacaoVendavel(long id, long produtoId, String produtoNome, String descricao, String sku, BigDecimal precoVenda,
                                   BigDecimal custo, int estoqueAtual, String imagem) {}
}
