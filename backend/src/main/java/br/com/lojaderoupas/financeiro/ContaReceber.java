package br.com.lojaderoupas.financeiro;

import br.com.lojaderoupas.shared.Moeda;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** Dívida gerada pela parte fiado de uma venda, ou uma parcela do crediário. */
@Entity
class ContaReceber {
    static final String ABERTA = "ABERTA";
    static final String QUITADA = "QUITADA";
    static final String CANCELADA = "CANCELADA";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long clienteId;
    private Long vendaId;
    private String tipo;
    private int parcela;
    private int totalParcelas;
    private BigDecimal valorOriginal;
    private BigDecimal saldo;
    private LocalDate vencimento;
    private String status;
    private LocalDateTime criadoEm;

    protected ContaReceber() {}

    ContaReceber(Long clienteId, Long vendaId, FormaPagamento tipo, int parcela, int totalParcelas, BigDecimal valor, LocalDate vencimento,
                 LocalDateTime criadoEm) {
        if (!tipo.isCredito()) throw new IllegalArgumentException("Tipo de conta inválido");
        this.clienteId = clienteId;
        this.vendaId = vendaId;
        this.tipo = tipo.name();
        this.parcela = parcela;
        this.totalParcelas = totalParcelas;
        this.valorOriginal = valor;
        this.saldo = valor;
        this.vencimento = vencimento;
        this.status = ABERTA;
        this.criadoEm = criadoEm;
    }

    void abater(BigDecimal valor) { definirSaldo(saldo.subtract(valor)); }

    void devolver(BigDecimal valor) { definirSaldo(saldo.add(valor)); }

    void cancelar() {
        if (saldo.compareTo(valorOriginal) != 0) throw new IllegalStateException("Conta com recebimentos");
        saldo = Moeda.ZERO;
        status = CANCELADA;
    }

    void definirVencimento(LocalDate vencimento) { this.vencimento = vencimento; }

    private void definirSaldo(BigDecimal novo) {
        if (CANCELADA.equals(status) || novo.signum() < 0 || novo.compareTo(valorOriginal) > 0) throw new IllegalStateException("Saldo inválido");
        saldo = novo;
        status = novo.signum() == 0 ? QUITADA : ABERTA;
    }

    boolean isCrediario() { return FormaPagamento.CREDIARIO.name().equals(tipo); }
    boolean isAberta() { return ABERTA.equals(status); }
    Long getId() { return id; }
    Long getClienteId() { return clienteId; }
    Long getVendaId() { return vendaId; }
    BigDecimal getValorOriginal() { return valorOriginal; }
    BigDecimal getSaldo() { return saldo; }
    LocalDate getVencimento() { return vencimento; }
}
