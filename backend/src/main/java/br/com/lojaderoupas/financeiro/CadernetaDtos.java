package br.com.lojaderoupas.financeiro;

import br.com.lojaderoupas.shared.DinheiroPositivo;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.List;

public final class CadernetaDtos {

    private CadernetaDtos() {}

    /** Sem contaReceberId, abate das dívidas mais antigas para as mais novas. */
    public record NovoRecebimento(
        @DinheiroPositivo BigDecimal valor,
        @NotNull(message = "Informe a forma de pagamento.") FormaPagamento forma,
        LocalDateTime dataHora,
        @Size(max = 200, message = "Use até 200 caracteres.") String observacao,
        Long contaReceberId,
        /** Momento em que o caixa registrou o pagamento (usado só se chegar atrasado pela fila offline). */
        OffsetDateTime registradoNoCaixaEm) {}

    public record NovoVencimento(LocalDate vencimento) {}

    public record Alocacao(long contaReceberId, long vendaId, BigDecimal valor) {}

    public record ReciboResponse(long id, long clienteId, String cliente, BigDecimal valor, String forma, LocalDateTime dataHora, String natureza,
                                 BigDecimal saldoDevedor, List<Alocacao> alocacoes) {}

    public record Devedor(long clienteId, String nome, String telefone, boolean ativo, BigDecimal saldo, BigDecimal vencido, LocalDate proximoVencimento,
                          LocalDateTime ultimoPagamento) {}

    public record Conta(long id, long vendaId, LocalDateTime dataVenda, String tipo, int parcela, int totalParcelas, BigDecimal valorOriginal, BigDecimal saldo, LocalDate vencimento, String status, boolean vencida) {}

    /** dataHora: quando o fato ocorreu; registradoEm: quando foi lançado no sistema. */
    public record Lancamento(long id, LocalDateTime dataHora, LocalDateTime registradoEm, String tipo, String descricao, BigDecimal valor, BigDecimal saldoApos, Long vendaId,
                             Long recebimentoId, String forma, boolean estornado, BigDecimal valorEstornado, List<Alocacao> abatimentos) {}

    public record Extrato(long clienteId, String nome, String telefone, boolean ativo, BigDecimal saldo, BigDecimal vencido, List<Conta> contas, List<Lancamento> lancamentos) {}
}
