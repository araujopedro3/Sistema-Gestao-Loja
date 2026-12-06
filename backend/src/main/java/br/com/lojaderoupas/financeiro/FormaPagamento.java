package br.com.lojaderoupas.financeiro;

/**
 * Formas aceitas em vendas. FIADO e CREDIARIO não são dinheiro recebido: geram contas a receber.
 * FIADO é uma única dívida (vencimento opcional); CREDIARIO é o parcelado da loja, sem juros, com vencimento por parcela.
 */
public enum FormaPagamento {
    DINHEIRO, PIX, DEBITO, CREDITO, FIADO, CREDIARIO;

    public boolean isRecebimento() { return !isCredito(); }

    public boolean isCredito() { return this == FIADO || this == CREDIARIO; }
}
