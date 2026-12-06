package br.com.lojaderoupas.financeiro;

import br.com.lojaderoupas.shared.DinheiroPositivo;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public final class ContaPagarDtos {

    private ContaPagarDtos() {}

    public record PagamentoAVista(@NotNull(message = "Informe a forma de pagamento.") FormaDesembolso forma, LocalDateTime dataHora) {}

    public record NovaConta(
        @NotBlank(message = "Informe a descrição.") @Size(max = 160, message = "Use até 160 caracteres.") String descricao,
        @NotNull(message = "Selecione a categoria.") CategoriaDespesa categoria,
        Long fornecedorId,
        @DinheiroPositivo BigDecimal valor,
        LocalDate competencia,
        @NotNull(message = "Informe o vencimento.") LocalDate vencimento,
        @Size(max = 500, message = "Use até 500 caracteres.") String observacao,
        @Valid PagamentoAVista pagamentoAVista) {}

    public record EditarConta(
        @NotBlank(message = "Informe a descrição.") @Size(max = 160, message = "Use até 160 caracteres.") String descricao,
        @NotNull(message = "Selecione a categoria.") CategoriaDespesa categoria,
        Long fornecedorId,
        @NotNull(message = "Informe o vencimento.") LocalDate vencimento,
        @Size(max = 500, message = "Use até 500 caracteres.") String observacao) {}

    public record NovoPagamento(
        @DinheiroPositivo BigDecimal valor,
        @NotNull(message = "Informe a forma de pagamento.") FormaDesembolso forma,
        LocalDateTime dataHora,
        @Size(max = 200, message = "Use até 200 caracteres.") String observacao) {}

    public record ContaResumo(long id, String descricao, String categoria, Long fornecedorId, String fornecedor, BigDecimal valorOriginal, BigDecimal saldo,
                              LocalDate competencia, LocalDate vencimento, String status, boolean vencida) {}

    public record Pagamento(long id, String natureza, BigDecimal valor, String forma, LocalDateTime dataHora, String observacao, boolean estornado) {}

    public record Referencia(long id, String nome) {}

    public record ContaDetalhe(long id, String descricao, String categoria, Referencia fornecedor, BigDecimal valorOriginal, BigDecimal saldo,
                               LocalDate competencia, LocalDate vencimento, String status, boolean vencida, String observacao, String motivoCancelamento,
                               List<Pagamento> pagamentos) {}

    public record Totais(BigDecimal emAberto, BigDecimal vencido, BigDecimal venceEm7Dias) {}
}
