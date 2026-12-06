-- Valores monetários: DECIMAL(15,2). Datas/horas: horário de Brasília (DATETIME).
-- Histórico operacional/financeiro: FKs sem cascata (RESTRICT). Correções são feitas por estorno.

CREATE TABLE usuario (
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    nome            VARCHAR(120) NOT NULL,
    email           VARCHAR(160) NOT NULL,
    senha_hash      VARCHAR(100) NOT NULL,
    ativo           BOOLEAN      NOT NULL DEFAULT TRUE,
    ultimo_login_em DATETIME(6)  NULL,
    criado_em       DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_usuario_email UNIQUE (email)
) ENGINE = InnoDB;

-- Uma única linha (sem multiempresa no MVP).
CREATE TABLE loja (
    id                    BIGINT       NOT NULL,
    nome                  VARCHAR(120) NOT NULL,
    documento             VARCHAR(20)  NULL,
    telefone              VARCHAR(20)  NULL,
    email                 VARCHAR(160) NULL,
    endereco              VARCHAR(255) NULL,
    estoque_minimo_padrao INT          NOT NULL DEFAULT 1,
    atualizado_em         DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT ck_loja_unica CHECK (id = 1),
    CONSTRAINT ck_loja_estoque_minimo CHECK (estoque_minimo_padrao >= 0)
) ENGINE = InnoDB;

INSERT INTO loja (id, nome, estoque_minimo_padrao, atualizado_em) VALUES (1, 'Minha loja', 1, NOW(6));

CREATE TABLE categoria (
    id    BIGINT      NOT NULL AUTO_INCREMENT,
    nome  VARCHAR(80) NOT NULL,
    ativo BOOLEAN     NOT NULL DEFAULT TRUE,
    PRIMARY KEY (id),
    CONSTRAINT uk_categoria_nome UNIQUE (nome)
) ENGINE = InnoDB;

CREATE TABLE marca (
    id    BIGINT      NOT NULL AUTO_INCREMENT,
    nome  VARCHAR(80) NOT NULL,
    ativo BOOLEAN     NOT NULL DEFAULT TRUE,
    PRIMARY KEY (id),
    CONSTRAINT uk_marca_nome UNIQUE (nome)
) ENGINE = InnoDB;

CREATE TABLE fornecedor (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    nome        VARCHAR(160) NOT NULL,
    documento   VARCHAR(20)  NULL,
    telefone    VARCHAR(20)  NULL,
    email       VARCHAR(160) NULL,
    observacoes VARCHAR(1000) NULL,
    ativo       BOOLEAN      NOT NULL DEFAULT TRUE,
    criado_em   DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    KEY ix_fornecedor_nome (nome)
) ENGINE = InnoDB;

CREATE TABLE cliente (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    nome        VARCHAR(160) NOT NULL,
    cpf         VARCHAR(11)  NULL,
    telefone    VARCHAR(20)  NULL,
    email       VARCHAR(160) NULL,
    endereco    VARCHAR(255) NULL,
    observacoes VARCHAR(1000) NULL,
    ativo       BOOLEAN      NOT NULL DEFAULT TRUE,
    criado_em   DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_cliente_cpf UNIQUE (cpf),
    KEY ix_cliente_nome (nome)
) ENGINE = InnoDB;

CREATE TABLE produto (
    id               BIGINT        NOT NULL AUTO_INCREMENT,
    nome             VARCHAR(160)  NOT NULL,
    descricao        VARCHAR(2000) NULL,
    categoria_id     BIGINT        NULL,
    marca_id         BIGINT        NULL,
    possui_variacoes BOOLEAN       NOT NULL,
    ativo            BOOLEAN       NOT NULL DEFAULT TRUE,
    criado_em        DATETIME(6)   NOT NULL,
    atualizado_em    DATETIME(6)   NOT NULL,
    PRIMARY KEY (id),
    KEY ix_produto_nome (nome),
    CONSTRAINT fk_produto_categoria FOREIGN KEY (categoria_id) REFERENCES categoria (id),
    CONSTRAINT fk_produto_marca FOREIGN KEY (marca_id) REFERENCES marca (id)
) ENGINE = InnoDB;

-- Unidade vendável. Produto simples possui exatamente uma variação sem atributos.
-- Atributos ausentes são '' (e não NULL) para que a unicidade da combinação funcione.
CREATE TABLE variacao_produto (
    id             BIGINT        NOT NULL AUTO_INCREMENT,
    produto_id     BIGINT        NOT NULL,
    sku            VARCHAR(60)   NOT NULL,
    tamanho        VARCHAR(30)   NOT NULL DEFAULT '',
    cor            VARCHAR(40)   NOT NULL DEFAULT '',
    modelo         VARCHAR(60)   NOT NULL DEFAULT '',
    custo          DECIMAL(15,2) NOT NULL,
    preco_venda    DECIMAL(15,2) NOT NULL,
    estoque_atual  INT           NOT NULL DEFAULT 0,
    estoque_minimo INT           NOT NULL DEFAULT 0,
    ativo          BOOLEAN       NOT NULL DEFAULT TRUE,
    criado_em      DATETIME(6)   NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_variacao_sku UNIQUE (sku),
    CONSTRAINT uk_variacao_combinacao UNIQUE (produto_id, tamanho, cor, modelo),
    CONSTRAINT fk_variacao_produto FOREIGN KEY (produto_id) REFERENCES produto (id),
    CONSTRAINT ck_variacao_estoque CHECK (estoque_atual >= 0),
    CONSTRAINT ck_variacao_minimo CHECK (estoque_minimo >= 0),
    CONSTRAINT ck_variacao_valores CHECK (custo >= 0 AND preco_venda >= 0)
) ENGINE = InnoDB;

CREATE TABLE imagem_produto (
    id         BIGINT      NOT NULL AUTO_INCREMENT,
    produto_id BIGINT      NOT NULL,
    arquivo    VARCHAR(60) NOT NULL,
    principal  BOOLEAN     NOT NULL DEFAULT FALSE,
    criado_em  DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_imagem_arquivo UNIQUE (arquivo),
    CONSTRAINT fk_imagem_produto FOREIGN KEY (produto_id) REFERENCES produto (id)
) ENGINE = InnoDB;

CREATE TABLE venda (
    id                  BIGINT        NOT NULL AUTO_INCREMENT,
    cliente_id          BIGINT        NULL,
    usuario_id          BIGINT        NOT NULL,
    status              VARCHAR(20)   NOT NULL,
    data_venda          DATETIME(6)   NOT NULL,
    subtotal            DECIMAL(15,2) NOT NULL,
    desconto            DECIMAL(15,2) NOT NULL,
    total               DECIMAL(15,2) NOT NULL,
    custo_total         DECIMAL(15,2) NOT NULL,
    observacao          VARCHAR(500)  NULL,
    criado_em           DATETIME(6)   NOT NULL,
    cancelada_em        DATETIME(6)   NULL,
    cancelada_por       BIGINT        NULL,
    motivo_cancelamento VARCHAR(255)  NULL,
    PRIMARY KEY (id),
    KEY ix_venda_data (data_venda, status),
    KEY ix_venda_cliente (cliente_id, data_venda),
    CONSTRAINT fk_venda_cliente FOREIGN KEY (cliente_id) REFERENCES cliente (id),
    CONSTRAINT fk_venda_usuario FOREIGN KEY (usuario_id) REFERENCES usuario (id),
    CONSTRAINT fk_venda_cancelada_por FOREIGN KEY (cancelada_por) REFERENCES usuario (id),
    CONSTRAINT ck_venda_valores CHECK (desconto >= 0 AND total >= 0 AND total = subtotal - desconto),
    CONSTRAINT ck_venda_status CHECK (
        (status = 'CONFIRMADA' AND cancelada_em IS NULL) OR
        (status = 'CANCELADA' AND cancelada_em IS NOT NULL AND motivo_cancelamento IS NOT NULL))
) ENGINE = InnoDB;

-- Fotografia histórica: descrição, preço e custo não mudam quando o produto muda.
CREATE TABLE item_venda (
    id                 BIGINT        NOT NULL AUTO_INCREMENT,
    venda_id           BIGINT        NOT NULL,
    variacao_id        BIGINT        NOT NULL,
    produto_nome       VARCHAR(160)  NOT NULL,
    variacao_descricao VARCHAR(140)  NOT NULL DEFAULT '',
    sku                VARCHAR(60)   NOT NULL,
    quantidade         INT           NOT NULL,
    preco_unitario     DECIMAL(15,2) NOT NULL,
    custo_unitario     DECIMAL(15,2) NOT NULL,
    desconto           DECIMAL(15,2) NOT NULL DEFAULT 0,
    total              DECIMAL(15,2) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_item_venda_variacao UNIQUE (venda_id, variacao_id),
    KEY ix_item_variacao (variacao_id),
    CONSTRAINT fk_item_venda FOREIGN KEY (venda_id) REFERENCES venda (id),
    CONSTRAINT fk_item_variacao FOREIGN KEY (variacao_id) REFERENCES variacao_produto (id),
    CONSTRAINT ck_item_quantidade CHECK (quantidade > 0),
    CONSTRAINT ck_item_valores CHECK (desconto >= 0 AND total >= 0 AND total = preco_unitario * quantidade - desconto)
) ENGINE = InnoDB;

CREATE TABLE movimentacao_estoque (
    id              BIGINT        NOT NULL AUTO_INCREMENT,
    variacao_id     BIGINT        NOT NULL,
    tipo            VARCHAR(30)   NOT NULL,
    quantidade      INT           NOT NULL COMMENT 'Com sinal: positivo entra, negativo sai',
    saldo_anterior  INT           NOT NULL,
    saldo_posterior INT           NOT NULL,
    custo_unitario  DECIMAL(15,2) NULL,
    motivo          VARCHAR(255)  NOT NULL,
    origem          VARCHAR(20)   NOT NULL,
    item_venda_id   BIGINT        NULL,
    fornecedor_id   BIGINT        NULL,
    usuario_id      BIGINT        NOT NULL,
    data_hora       DATETIME(6)   NOT NULL,
    PRIMARY KEY (id),
    -- Garante no banco: uma única baixa e um único estorno por item de venda.
    CONSTRAINT uk_mov_item_tipo UNIQUE (item_venda_id, tipo),
    KEY ix_mov_variacao_data (variacao_id, data_hora),
    KEY ix_mov_data (data_hora),
    CONSTRAINT fk_mov_variacao FOREIGN KEY (variacao_id) REFERENCES variacao_produto (id),
    CONSTRAINT fk_mov_item FOREIGN KEY (item_venda_id) REFERENCES item_venda (id),
    CONSTRAINT fk_mov_fornecedor FOREIGN KEY (fornecedor_id) REFERENCES fornecedor (id),
    CONSTRAINT fk_mov_usuario FOREIGN KEY (usuario_id) REFERENCES usuario (id),
    CONSTRAINT ck_mov_saldo CHECK (quantidade <> 0 AND saldo_posterior >= 0 AND saldo_posterior = saldo_anterior + quantidade),
    CONSTRAINT ck_mov_origem CHECK (
        (origem = 'MANUAL' AND item_venda_id IS NULL AND tipo IN ('ENTRADA', 'SAIDA', 'AJUSTE')) OR
        (origem = 'VENDA' AND item_venda_id IS NOT NULL AND tipo IN ('VENDA', 'CANCELAMENTO_VENDA')))
) ENGINE = InnoDB;

-- Débito gerado pela parte fiado de uma venda. O saldo só muda por alocações rastreáveis.
CREATE TABLE conta_receber (
    id             BIGINT        NOT NULL AUTO_INCREMENT,
    cliente_id     BIGINT        NOT NULL,
    venda_id       BIGINT        NOT NULL,
    valor_original DECIMAL(15,2) NOT NULL,
    saldo          DECIMAL(15,2) NOT NULL,
    vencimento     DATE          NULL COMMENT 'Nulo = sem vencimento acordado (nunca é atraso)',
    status         VARCHAR(20)   NOT NULL,
    criado_em      DATETIME(6)   NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_conta_receber_venda UNIQUE (venda_id),
    KEY ix_cr_cliente (cliente_id, status),
    KEY ix_cr_vencimento (status, vencimento),
    CONSTRAINT fk_cr_cliente FOREIGN KEY (cliente_id) REFERENCES cliente (id),
    CONSTRAINT fk_cr_venda FOREIGN KEY (venda_id) REFERENCES venda (id),
    CONSTRAINT ck_cr_valores CHECK (valor_original > 0 AND saldo >= 0 AND saldo <= valor_original),
    CONSTRAINT ck_cr_status CHECK (
        (status = 'ABERTA' AND saldo > 0) OR (status IN ('QUITADA', 'CANCELADA') AND saldo = 0))
) ENGINE = InnoDB;

-- Dinheiro efetivamente recebido (append-only). Estorno é uma nova linha, única por original.
CREATE TABLE recebimento (
    id            BIGINT        NOT NULL AUTO_INCREMENT,
    natureza      VARCHAR(10)   NOT NULL,
    origem        VARCHAR(15)   NOT NULL,
    venda_id      BIGINT        NULL,
    cliente_id    BIGINT        NULL,
    valor         DECIMAL(15,2) NOT NULL,
    forma         VARCHAR(20)   NOT NULL,
    data_hora     DATETIME(6)   NOT NULL,
    observacao    VARCHAR(255)  NULL,
    estorno_de_id BIGINT        NULL,
    usuario_id    BIGINT        NOT NULL,
    criado_em     DATETIME(6)   NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_recebimento_estorno UNIQUE (estorno_de_id),
    KEY ix_recebimento_data (data_hora),
    KEY ix_recebimento_venda (venda_id),
    KEY ix_recebimento_cliente (cliente_id, data_hora),
    CONSTRAINT fk_rec_venda FOREIGN KEY (venda_id) REFERENCES venda (id),
    CONSTRAINT fk_rec_cliente FOREIGN KEY (cliente_id) REFERENCES cliente (id),
    CONSTRAINT fk_rec_estorno FOREIGN KEY (estorno_de_id) REFERENCES recebimento (id),
    CONSTRAINT fk_rec_usuario FOREIGN KEY (usuario_id) REFERENCES usuario (id),
    CONSTRAINT ck_rec_valor CHECK (valor > 0),
    CONSTRAINT ck_rec_forma CHECK (forma IN ('DINHEIRO', 'PIX', 'DEBITO', 'CREDITO')),
    CONSTRAINT ck_rec_natureza CHECK (
        (natureza = 'ENTRADA' AND estorno_de_id IS NULL) OR (natureza = 'ESTORNO' AND estorno_de_id IS NOT NULL)),
    CONSTRAINT ck_rec_origem CHECK (
        (origem = 'VENDA' AND venda_id IS NOT NULL) OR
        (origem = 'CADERNETA' AND venda_id IS NULL AND cliente_id IS NOT NULL))
) ENGINE = InnoDB;

-- Vínculo de cada recebimento da caderneta com a(s) dívida(s) abatida(s).
CREATE TABLE alocacao_recebimento (
    id               BIGINT        NOT NULL AUTO_INCREMENT,
    recebimento_id   BIGINT        NOT NULL,
    conta_receber_id BIGINT        NOT NULL,
    valor            DECIMAL(15,2) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_alocacao UNIQUE (recebimento_id, conta_receber_id),
    KEY ix_alocacao_conta (conta_receber_id),
    CONSTRAINT fk_aloc_recebimento FOREIGN KEY (recebimento_id) REFERENCES recebimento (id),
    CONSTRAINT fk_aloc_conta FOREIGN KEY (conta_receber_id) REFERENCES conta_receber (id),
    CONSTRAINT ck_aloc_valor CHECK (valor > 0)
) ENGINE = InnoDB;

-- Livro-razão da caderneta por cliente (append-only, valor com sinal).
CREATE TABLE lancamento_caderneta (
    id             BIGINT        NOT NULL AUTO_INCREMENT,
    cliente_id     BIGINT        NOT NULL,
    tipo           VARCHAR(25)   NOT NULL,
    valor          DECIMAL(15,2) NOT NULL COMMENT 'Positivo aumenta a dívida, negativo reduz',
    saldo_apos     DECIMAL(15,2) NOT NULL,
    venda_id       BIGINT        NULL,
    recebimento_id BIGINT        NULL,
    descricao      VARCHAR(255)  NOT NULL,
    usuario_id     BIGINT        NOT NULL,
    data_hora      DATETIME(6)   NOT NULL,
    PRIMARY KEY (id),
    KEY ix_lanc_cliente (cliente_id, id),
    CONSTRAINT uk_lanc_venda UNIQUE (venda_id, tipo),
    CONSTRAINT uk_lanc_recebimento UNIQUE (recebimento_id),
    CONSTRAINT fk_lanc_cliente FOREIGN KEY (cliente_id) REFERENCES cliente (id),
    CONSTRAINT fk_lanc_venda FOREIGN KEY (venda_id) REFERENCES venda (id),
    CONSTRAINT fk_lanc_recebimento FOREIGN KEY (recebimento_id) REFERENCES recebimento (id),
    CONSTRAINT fk_lanc_usuario FOREIGN KEY (usuario_id) REFERENCES usuario (id),
    CONSTRAINT ck_lanc_saldo CHECK (saldo_apos >= 0),
    CONSTRAINT ck_lanc_tipo CHECK (
        (tipo = 'DEBITO_VENDA' AND valor > 0 AND venda_id IS NOT NULL) OR
        (tipo = 'CANCELAMENTO_VENDA' AND valor < 0 AND venda_id IS NOT NULL) OR
        (tipo = 'PAGAMENTO' AND valor < 0 AND recebimento_id IS NOT NULL) OR
        (tipo = 'ESTORNO_PAGAMENTO' AND valor > 0 AND recebimento_id IS NOT NULL))
) ENGINE = InnoDB;

-- Contas a pagar e despesas (despesa à vista = conta já quitada no lançamento).
CREATE TABLE conta_pagar (
    id                  BIGINT        NOT NULL AUTO_INCREMENT,
    descricao           VARCHAR(160)  NOT NULL,
    categoria           VARCHAR(30)   NOT NULL,
    fornecedor_id       BIGINT        NULL,
    valor_original      DECIMAL(15,2) NOT NULL,
    saldo               DECIMAL(15,2) NOT NULL,
    competencia         DATE          NOT NULL,
    vencimento          DATE          NOT NULL,
    status              VARCHAR(20)   NOT NULL,
    observacao          VARCHAR(500)  NULL,
    motivo_cancelamento VARCHAR(255)  NULL,
    usuario_id          BIGINT        NOT NULL,
    criado_em           DATETIME(6)   NOT NULL,
    PRIMARY KEY (id),
    KEY ix_cp_vencimento (status, vencimento),
    KEY ix_cp_competencia (competencia),
    CONSTRAINT fk_cp_fornecedor FOREIGN KEY (fornecedor_id) REFERENCES fornecedor (id),
    CONSTRAINT fk_cp_usuario FOREIGN KEY (usuario_id) REFERENCES usuario (id),
    CONSTRAINT ck_cp_valores CHECK (valor_original > 0 AND saldo >= 0 AND saldo <= valor_original),
    CONSTRAINT ck_cp_status CHECK (
        (status = 'ABERTA' AND saldo > 0) OR (status IN ('QUITADA', 'CANCELADA') AND saldo = 0))
) ENGINE = InnoDB;

-- Dinheiro efetivamente pago (append-only).
CREATE TABLE pagamento_realizado (
    id             BIGINT        NOT NULL AUTO_INCREMENT,
    conta_pagar_id BIGINT        NOT NULL,
    natureza       VARCHAR(10)   NOT NULL,
    valor          DECIMAL(15,2) NOT NULL,
    forma          VARCHAR(20)   NOT NULL,
    data_hora      DATETIME(6)   NOT NULL,
    observacao     VARCHAR(255)  NULL,
    estorno_de_id  BIGINT        NULL,
    usuario_id     BIGINT        NOT NULL,
    criado_em      DATETIME(6)   NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_pagamento_estorno UNIQUE (estorno_de_id),
    KEY ix_pagamento_conta (conta_pagar_id),
    KEY ix_pagamento_data (data_hora),
    CONSTRAINT fk_pag_conta FOREIGN KEY (conta_pagar_id) REFERENCES conta_pagar (id),
    CONSTRAINT fk_pag_estorno FOREIGN KEY (estorno_de_id) REFERENCES pagamento_realizado (id),
    CONSTRAINT fk_pag_usuario FOREIGN KEY (usuario_id) REFERENCES usuario (id),
    CONSTRAINT ck_pag_valor CHECK (valor > 0),
    CONSTRAINT ck_pag_forma CHECK (forma IN ('DINHEIRO', 'PIX', 'DEBITO', 'CREDITO', 'BOLETO', 'TRANSFERENCIA')),
    CONSTRAINT ck_pag_natureza CHECK (
        (natureza = 'PAGAMENTO' AND estorno_de_id IS NULL) OR (natureza = 'ESTORNO' AND estorno_de_id IS NOT NULL))
) ENGINE = InnoDB;

-- Impede confirmação duplicada: a chave é inserida na MESMA transação da operação.
CREATE TABLE operacao_idempotente (
    chave      VARCHAR(36) NOT NULL,
    operacao   VARCHAR(40) NOT NULL,
    hash_dados VARCHAR(64) NOT NULL,
    recurso_id BIGINT      NULL,
    criado_em  DATETIME(6) NOT NULL,
    PRIMARY KEY (chave)
) ENGINE = InnoDB;

CREATE TABLE auditoria (
    id          BIGINT        NOT NULL AUTO_INCREMENT,
    data_hora   DATETIME(6)   NOT NULL,
    usuario_id  BIGINT        NULL,
    acao        VARCHAR(60)   NOT NULL,
    entidade    VARCHAR(40)   NOT NULL,
    entidade_id BIGINT        NULL,
    detalhes    VARCHAR(1000) NULL,
    ip          VARCHAR(45)   NULL,
    PRIMARY KEY (id),
    KEY ix_auditoria_data (data_hora),
    KEY ix_auditoria_entidade (entidade, entidade_id),
    CONSTRAINT fk_auditoria_usuario FOREIGN KEY (usuario_id) REFERENCES usuario (id)
) ENGINE = InnoDB;
