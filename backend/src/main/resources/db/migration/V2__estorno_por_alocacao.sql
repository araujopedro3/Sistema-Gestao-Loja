-- Um recebimento da caderneta pode abater várias compras; cada parte passa a poder ser desfeita separadamente.
-- A garantia de "estornar uma única vez" vai do recebimento inteiro para cada alocação.
ALTER TABLE alocacao_recebimento
    ADD COLUMN estorna_alocacao_id BIGINT NULL,
    ADD CONSTRAINT uk_alocacao_estorno UNIQUE (estorna_alocacao_id),
    ADD CONSTRAINT fk_alocacao_estorno FOREIGN KEY (estorna_alocacao_id) REFERENCES alocacao_recebimento (id);

-- Estornos já registrados: vincula cada parte devolvida à parte original.
UPDATE alocacao_recebimento e
    JOIN recebimento r ON r.id = e.recebimento_id AND r.natureza = 'ESTORNO'
    JOIN alocacao_recebimento o ON o.recebimento_id = r.estorno_de_id AND o.conta_receber_id = e.conta_receber_id
SET e.estorna_alocacao_id = o.id;

-- Recebimentos feitos na própria venda continuam com um único estorno (o do cancelamento).
ALTER TABLE recebimento
    ADD KEY ix_recebimento_estorno (estorno_de_id),
    ADD COLUMN estorno_de_venda_id BIGINT GENERATED ALWAYS AS (IF(origem = 'VENDA', estorno_de_id, NULL)) VIRTUAL,
    ADD CONSTRAINT uk_recebimento_estorno_venda UNIQUE (estorno_de_venda_id),
    DROP INDEX uk_recebimento_estorno;
