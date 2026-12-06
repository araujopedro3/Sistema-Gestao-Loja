package br.com.lojaderoupas.estoque;

import br.com.lojaderoupas.shared.Dinheiro;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public final class EstoqueDtos {

    private EstoqueDtos() {}

    /** Em AJUSTE, "quantidade" é o saldo contado e "saldoVisto" o saldo exibido ao usuário. */
    public record NovaMovimentacao(
        @NotNull(message = "Selecione o produto.") Long variacaoId,
        @NotNull(message = "Informe o tipo.") TipoMovimentacao tipo,
        @NotNull(message = "Informe a quantidade.") @Min(value = 0, message = "Não pode ser negativa.") @Max(value = 100000, message = "Quantidade muito alta.") Integer quantidade,
        Integer saldoVisto,
        @NotBlank(message = "Informe o motivo.") @Size(max = 200, message = "Use até 200 caracteres.") String motivo,
        @Dinheiro BigDecimal custoUnitario,
        Boolean atualizarCusto,
        Long fornecedorId) {}

    public record MovimentacaoResponse(long id, LocalDateTime dataHora, long variacaoId, long produtoId, String produtoNome, String descricao, String sku,
                                       String tipo, int quantidade, int saldoAnterior, int saldoPosterior, BigDecimal custoUnitario, String motivo,
                                       String origem, Long vendaId, String fornecedor) {}

    public record SaldoResponse(long variacaoId, long produtoId, String produtoNome, String descricao, String sku, String categoria, int estoqueAtual,
                                int estoqueMinimo, BigDecimal custo, BigDecimal precoVenda, boolean ativo) {}
}
