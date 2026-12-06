package br.com.lojaderoupas.financeiro;

import br.com.lojaderoupas.shared.Moeda;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
class ContaPagar {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String descricao;
    private String categoria;
    private Long fornecedorId;
    private BigDecimal valorOriginal;
    private BigDecimal saldo;
    private LocalDate competencia;
    private LocalDate vencimento;
    private String status = "ABERTA";
    private String observacao;
    private String motivoCancelamento;
    private Long usuarioId;
    private LocalDateTime criadoEm;

    protected ContaPagar() {}

    ContaPagar(BigDecimal valor, LocalDate competencia, Long usuarioId, LocalDateTime criadoEm) {
        this.valorOriginal = valor;
        this.saldo = valor;
        this.competencia = competencia;
        this.usuarioId = usuarioId;
        this.criadoEm = criadoEm;
    }

    /** O valor não é editável: para corrigi-lo, cancele a conta e lance outra. */
    void descrever(String descricao, CategoriaDespesa categoria, Long fornecedorId, LocalDate vencimento, String observacao) {
        this.descricao = descricao;
        this.categoria = categoria.name();
        this.fornecedorId = fornecedorId;
        this.vencimento = vencimento;
        this.observacao = observacao;
    }

    void pagar(BigDecimal valor) { definirSaldo(saldo.subtract(valor)); }

    void devolver(BigDecimal valor) { definirSaldo(saldo.add(valor)); }

    void cancelar(String motivo) {
        if (saldo.compareTo(valorOriginal) != 0) throw new IllegalStateException("Conta com pagamentos");
        saldo = Moeda.ZERO;
        status = "CANCELADA";
        motivoCancelamento = motivo;
    }

    private void definirSaldo(BigDecimal novo) {
        if ("CANCELADA".equals(status) || novo.signum() < 0 || novo.compareTo(valorOriginal) > 0) throw new IllegalStateException("Saldo inválido");
        saldo = novo;
        status = novo.signum() == 0 ? "QUITADA" : "ABERTA";
    }

    boolean isAberta() { return "ABERTA".equals(status); }
    boolean isCancelada() { return "CANCELADA".equals(status); }
    boolean isSemPagamentos() { return saldo.compareTo(valorOriginal) == 0; }
    Long getId() { return id; }
    Long getFornecedorId() { return fornecedorId; }
    BigDecimal getSaldo() { return saldo; }
    LocalDate getVencimento() { return vencimento; }
}
