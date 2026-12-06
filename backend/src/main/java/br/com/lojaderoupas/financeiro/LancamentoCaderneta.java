package br.com.lojaderoupas.financeiro;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Linha do livro-razão da caderneta. Imutável; valor com sinal (positivo aumenta a dívida). */
@Entity
class LancamentoCaderneta {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long clienteId;
    private String tipo;
    private BigDecimal valor;
    private BigDecimal saldoApos;
    private Long vendaId;
    private Long recebimentoId;
    private String descricao;
    private Long usuarioId;
    private LocalDateTime dataHora;

    protected LancamentoCaderneta() {}

    LancamentoCaderneta(Long clienteId, String tipo, BigDecimal valor, BigDecimal saldoApos, Long vendaId, Long recebimentoId, String descricao,
                        Long usuarioId, LocalDateTime dataHora) {
        this.clienteId = clienteId;
        this.tipo = tipo;
        this.valor = valor;
        this.saldoApos = saldoApos;
        this.vendaId = vendaId;
        this.recebimentoId = recebimentoId;
        this.descricao = descricao;
        this.usuarioId = usuarioId;
        this.dataHora = dataHora;
    }
}
