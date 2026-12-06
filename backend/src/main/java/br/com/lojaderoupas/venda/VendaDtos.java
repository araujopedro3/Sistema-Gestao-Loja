package br.com.lojaderoupas.venda;

import br.com.lojaderoupas.financeiro.FormaPagamento;
import br.com.lojaderoupas.shared.Dinheiro;
import br.com.lojaderoupas.shared.DinheiroPositivo;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.List;

public final class VendaDtos {

    private VendaDtos() {}

    public record NovoItem(
        @NotNull(message = "Selecione o produto.") Long variacaoId,
        @NotNull(message = "Informe a quantidade.") @Min(value = 1, message = "A quantidade mínima é 1.") @Max(value = 10000, message = "Quantidade muito alta.") Integer quantidade,
        @Dinheiro BigDecimal desconto,
        /** Preço alterado no caixa (com confirmação na tela). Nulo = preço de tabela. */
        @Dinheiro BigDecimal precoUnitario,
        /** Preço de tabela que o caixa viu. Só é usado em venda que chegou atrasada pela fila offline. */
        @Dinheiro BigDecimal precoVisto,
        /** Peça dada sem cobrar (brinde). É a única forma de vender a R$ 0,00 um produto com preço. */
        Boolean bonificacao) {

        boolean isBonificacao() { return Boolean.TRUE.equals(bonificacao); }
    }

    /** Crediário: parcelas mensais iguais a partir do primeiro vencimento, sem juros. */
    public record Parcelamento(
        @NotNull(message = "Informe o número de parcelas.") @Min(value = 1, message = "Mínimo de 1 parcela.") @Max(value = 24, message = "Máximo de 24 parcelas.") Integer quantidade,
        @NotNull(message = "Informe o primeiro vencimento.") LocalDate primeiroVencimento) {}

    public record NovoPagamento(@NotNull(message = "Informe a forma de pagamento.") FormaPagamento forma, @DinheiroPositivo BigDecimal valor) {}

    public record NovaVenda(
        Long clienteId,
        LocalDateTime dataVenda,
        @NotEmpty(message = "Adicione ao menos um produto.") @Size(max = 200, message = "Máximo de 200 itens por venda.") List<@Valid @NotNull NovoItem> itens,
        @Dinheiro BigDecimal desconto,
        @NotNull(message = "Informe o pagamento.") @Size(max = 10, message = "Máximo de 10 pagamentos.") List<@Valid @NotNull NovoPagamento> pagamentos,
        LocalDate vencimentoFiado,
        @Valid Parcelamento parcelamento,
        /** Momento em que o caixa registrou a venda (usado só se ela chegar atrasada pela fila offline). */
        OffsetDateTime registradoNoCaixaEm,
        /** Dinheiro entregue pelo cliente, para calcular e registrar o troco. */
        @Dinheiro BigDecimal valorEntregue,
        @Size(max = 500, message = "Use até 500 caracteres.") String observacao) {}

    public record VendaResumo(long id, LocalDateTime dataVenda, String status, Long clienteId, String cliente, long pecas, BigDecimal total, String formas) {}

    public record Item(long id, long variacaoId, String produtoNome, String variacaoDescricao, String sku, int quantidade, BigDecimal precoUnitario,
                       BigDecimal precoTabela, BigDecimal custoUnitario, BigDecimal desconto, BigDecimal total, boolean bonificacao) {}

    public record Pagamento(String forma, BigDecimal valor) {}

    public record ContaReceber(long id, String tipo, int parcela, int totalParcelas, BigDecimal valorOriginal, BigDecimal saldo, LocalDate vencimento,
                               String status, boolean vencida) {}

    public record Cliente(long id, String nome) {}

    public record VendaDetalhe(long id, String status, LocalDateTime dataVenda, Cliente cliente, BigDecimal subtotal, BigDecimal desconto, BigDecimal total,
                               BigDecimal custoTotal, BigDecimal valorEntregue, BigDecimal troco, String observacao, LocalDateTime criadoEm,
                               LocalDateTime canceladaEm, String motivoCancelamento, List<Item> itens, List<Pagamento> pagamentos, List<ContaReceber> contas) {}
}
