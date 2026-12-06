package br.com.lojaderoupas.estoque;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Registro imutável de movimentação. */
@Entity
public class MovimentacaoEstoque {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long variacaoId;
    @Enumerated(EnumType.STRING)
    @org.hibernate.annotations.JdbcTypeCode(java.sql.Types.VARCHAR)
    private TipoMovimentacao tipo;
    private int quantidade;
    private int saldoAnterior;
    private int saldoPosterior;
    private BigDecimal custoUnitario;
    private String motivo;
    private String origem;
    private Long itemVendaId;
    private Long fornecedorId;
    private Long usuarioId;
    private LocalDateTime dataHora;

    protected MovimentacaoEstoque() {}

    MovimentacaoEstoque(Long variacaoId, TipoMovimentacao tipo, int quantidade, int saldoAnterior, int saldoPosterior, BigDecimal custoUnitario,
                        String motivo, Long itemVendaId, Long fornecedorId, Long usuarioId, LocalDateTime dataHora) {
        this.variacaoId = variacaoId;
        this.tipo = tipo;
        this.quantidade = quantidade;
        this.saldoAnterior = saldoAnterior;
        this.saldoPosterior = saldoPosterior;
        this.custoUnitario = custoUnitario;
        this.motivo = motivo;
        this.origem = itemVendaId == null ? "MANUAL" : "VENDA";
        this.itemVendaId = itemVendaId;
        this.fornecedorId = fornecedorId;
        this.usuarioId = usuarioId;
        this.dataHora = dataHora;
    }

    public Long getId() { return id; }
}
