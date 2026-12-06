-- PDV: crediário (parcelado da loja, sem juros), limite de fiado por cliente,
-- preço alterado no caixa e valor entregue em dinheiro (troco no cupom).

-- Limite de crédito (fiado + crediário) do cliente. Nulo = sem limite.
ALTER TABLE cliente
    ADD COLUMN limite_fiado DECIMAL(15,2) NULL AFTER observacoes,
    ADD CONSTRAINT ck_cliente_limite CHECK (limite_fiado IS NULL OR limite_fiado >= 0);

-- Dinheiro entregue pelo cliente; troco = valor_entregue - parte paga em dinheiro.
ALTER TABLE venda
    ADD COLUMN valor_entregue DECIMAL(15,2) NULL AFTER custo_total,
    ADD CONSTRAINT ck_venda_entregue CHECK (valor_entregue IS NULL OR valor_entregue > 0);

-- Preço de tabela quando o caixa alterou o preço do item (nulo = preço de tabela usado).
ALTER TABLE item_venda
    ADD COLUMN preco_tabela DECIMAL(15,2) NULL AFTER preco_unitario,
    ADD CONSTRAINT ck_item_preco CHECK (preco_unitario >= 0 AND (preco_tabela IS NULL OR preco_tabela >= 0));

-- Uma venda passa a poder ter várias contas a receber (parcelas do crediário).
-- O novo índice único é criado antes de remover o antigo, que sustenta a FK de venda_id.
ALTER TABLE conta_receber
    ADD COLUMN tipo VARCHAR(10) NOT NULL DEFAULT 'FIADO' AFTER venda_id,
    ADD COLUMN parcela INT NOT NULL DEFAULT 1 AFTER tipo,
    ADD COLUMN total_parcelas INT NOT NULL DEFAULT 1 AFTER parcela,
    ADD CONSTRAINT uk_conta_receber_parcela UNIQUE (venda_id, parcela);

ALTER TABLE conta_receber DROP INDEX uk_conta_receber_venda;

ALTER TABLE conta_receber
    ADD CONSTRAINT ck_cr_tipo CHECK (
        (tipo = 'FIADO' AND parcela = 1 AND total_parcelas = 1) OR
        (tipo = 'CREDIARIO' AND vencimento IS NOT NULL AND parcela BETWEEN 1 AND total_parcelas AND total_parcelas BETWEEN 1 AND 24));
