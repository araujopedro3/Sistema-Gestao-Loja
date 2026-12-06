package br.com.lojaderoupas.venda;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Venda confirmada. Depois de criada, a única transição possível é o cancelamento. */
@Entity
class Venda {
    static final String CONFIRMADA = "CONFIRMADA";
    static final String CANCELADA = "CANCELADA";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long clienteId;
    private Long usuarioId;
    private String status;
    private LocalDateTime dataVenda;
    private BigDecimal subtotal;
    private BigDecimal desconto;
    private BigDecimal total;
    private BigDecimal custoTotal;
    private BigDecimal valorEntregue;
    private String observacao;
    private LocalDateTime criadoEm;
    private LocalDateTime canceladaEm;
    private Long canceladaPor;
    private String motivoCancelamento;

    protected Venda() {}

    Venda(Long clienteId, Long usuarioId, LocalDateTime dataVenda, BigDecimal subtotal, BigDecimal desconto, BigDecimal custoTotal, BigDecimal valorEntregue,
          String observacao, LocalDateTime criadoEm) {
        this.clienteId = clienteId;
        this.usuarioId = usuarioId;
        this.status = CONFIRMADA;
        this.dataVenda = dataVenda;
        this.subtotal = subtotal;
        this.desconto = desconto;
        this.total = subtotal.subtract(desconto);
        this.custoTotal = custoTotal;
        this.valorEntregue = valorEntregue;
        this.observacao = observacao;
        this.criadoEm = criadoEm;
    }

    void cancelar(String motivo, long usuario, LocalDateTime quando) {
        if (isCancelada()) throw new IllegalStateException("Venda já cancelada");
        this.status = CANCELADA;
        this.motivoCancelamento = motivo;
        this.canceladaPor = usuario;
        this.canceladaEm = quando;
    }

    boolean isCancelada() { return CANCELADA.equals(status); }
    Long getId() { return id; }
    Long getClienteId() { return clienteId; }
    BigDecimal getTotal() { return total; }
}
