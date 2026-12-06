package br.com.lojaderoupas.financeiro;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Dinheiro que saiu (PAGAMENTO) ou voltou (ESTORNO). Imutável. */
@Entity
class PagamentoRealizado {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long contaPagarId;
    private String natureza;
    private BigDecimal valor;
    private String forma;
    private LocalDateTime dataHora;
    private String observacao;
    private Long estornoDeId;
    private Long usuarioId;
    private LocalDateTime criadoEm;

    protected PagamentoRealizado() {}

    private PagamentoRealizado(Long contaPagarId, String natureza, BigDecimal valor, String forma, LocalDateTime dataHora, String observacao,
                               Long estornoDeId, long usuarioId, LocalDateTime criadoEm) {
        this.contaPagarId = contaPagarId;
        this.natureza = natureza;
        this.valor = valor;
        this.forma = forma;
        this.dataHora = dataHora;
        this.observacao = observacao;
        this.estornoDeId = estornoDeId;
        this.usuarioId = usuarioId;
        this.criadoEm = criadoEm;
    }

    static PagamentoRealizado novo(long contaId, BigDecimal valor, FormaDesembolso forma, LocalDateTime quando, String observacao, long usuario, LocalDateTime agora) {
        return new PagamentoRealizado(contaId, "PAGAMENTO", valor, forma.name(), quando, observacao, null, usuario, agora);
    }

    PagamentoRealizado estorno(String motivo, long usuario, LocalDateTime agora) {
        return new PagamentoRealizado(contaPagarId, "ESTORNO", valor, forma, agora, motivo, id, usuario, agora);
    }

    boolean isEstorno() { return "ESTORNO".equals(natureza); }
    Long getId() { return id; }
    Long getContaPagarId() { return contaPagarId; }
    BigDecimal getValor() { return valor; }
}
