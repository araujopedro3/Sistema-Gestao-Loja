package br.com.lojaderoupas.financeiro;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Dinheiro que entrou (ENTRADA) ou foi devolvido (ESTORNO). Imutável. */
@Entity
class Recebimento {
    static final String ENTRADA = "ENTRADA";
    static final String ESTORNO = "ESTORNO";
    static final String VENDA = "VENDA";
    static final String CADERNETA = "CADERNETA";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String natureza;
    private String origem;
    private Long vendaId;
    private Long clienteId;
    private BigDecimal valor;
    private String forma;
    private LocalDateTime dataHora;
    private String observacao;
    private Long estornoDeId;
    private Long usuarioId;
    private LocalDateTime criadoEm;

    protected Recebimento() {}

    private Recebimento(String natureza, String origem, Long vendaId, Long clienteId, BigDecimal valor, String forma, LocalDateTime dataHora,
                        String observacao, Long estornoDeId, long usuarioId, LocalDateTime criadoEm) {
        this.natureza = natureza;
        this.origem = origem;
        this.vendaId = vendaId;
        this.clienteId = clienteId;
        this.valor = valor;
        this.forma = forma;
        this.dataHora = dataHora;
        this.observacao = observacao;
        this.estornoDeId = estornoDeId;
        this.usuarioId = usuarioId;
        this.criadoEm = criadoEm;
    }

    static Recebimento naVenda(long vendaId, Long clienteId, BigDecimal valor, FormaPagamento forma, LocalDateTime quando, long usuario, LocalDateTime agora) {
        return new Recebimento(ENTRADA, VENDA, vendaId, clienteId, valor, forma.name(), quando, null, null, usuario, agora);
    }

    static Recebimento naCaderneta(long clienteId, BigDecimal valor, FormaPagamento forma, LocalDateTime quando, String observacao, long usuario, LocalDateTime agora) {
        return new Recebimento(ENTRADA, CADERNETA, null, clienteId, valor, forma.name(), quando, observacao, null, usuario, agora);
    }

    Recebimento estorno(BigDecimal valor, String motivo, long usuario, LocalDateTime agora) {
        return new Recebimento(ESTORNO, origem, vendaId, clienteId, valor, forma, agora, motivo, id, usuario, agora);
    }

    boolean podeSerEstornadoNaCaderneta() { return ENTRADA.equals(natureza) && CADERNETA.equals(origem); }
    Long getId() { return id; }
    Long getClienteId() { return clienteId; }
    BigDecimal getValor() { return valor; }
}
