package br.com.lojaderoupas.financeiro;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.math.BigDecimal;

@Entity
class AlocacaoRecebimento {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long recebimentoId;
    private Long contaReceberId;
    private BigDecimal valor;
    private Long estornaAlocacaoId;

    protected AlocacaoRecebimento() {}

    AlocacaoRecebimento(Long recebimentoId, Long contaReceberId, BigDecimal valor) {
        this.recebimentoId = recebimentoId;
        this.contaReceberId = contaReceberId;
        this.valor = valor;
    }

    /** Parte devolvida: vinculada à parte original, que só pode ser devolvida uma vez (garantido no banco). */
    AlocacaoRecebimento estorno(Long recebimentoEstornoId) {
        var e = new AlocacaoRecebimento(recebimentoEstornoId, contaReceberId, valor);
        e.estornaAlocacaoId = id;
        return e;
    }

    Long getRecebimentoId() { return recebimentoId; }
    Long getContaReceberId() { return contaReceberId; }
    BigDecimal getValor() { return valor; }
}
