# Funcionalidades

**Início.** Vendido, recebido e a receber separados; resultado bruto com critério explícito; contas; estoque baixo; gráfico e filtro por período.

**Vendas.** Busca por nome, cor, tamanho ou SKU (leitor de código de barras funciona como teclado); desconto por item e na venda; dinheiro, Pix, débito, crédito e fiado, com divisão em até 4 formas; troco; data retroativa; atalhos F2 e Ctrl+Enter; rascunho recuperado; comprovante sem valor fiscal; cancelamento com motivo.

**Caixa (PDV).** À vista, Fiado ou Parcelado (crediário sem juros, entrada opcional, 1 a 24 parcelas com vencimento); atalhos F3 (busca), Enter (adiciona), F9 (finaliza); preço do item alterável só com confirmação (preço de tabela registrado); cadastro rápido de produto e cliente sem perder o carrinho; produto sem estoque bloqueado; valor entregue e troco no cupom; limite de fiado do cliente. Sem conexão com o sistema, vende pela cópia local e guarda na fila (indicador de conexão e pendências; tela Sincronização). Instalável como aplicativo (PWA).

**Caderneta.** Saldo e histórico por cliente, **Recebi** (valor e data) e **Não recebi** em cada compra, recebimento parcial, vencimento opcional (sem data não há atraso), estorno, indicação de quais compras cada pagamento abateu.

**Clientes e fornecedores.** Cadastro, CPF validado e único, histórico de compras e débitos; inativação em vez de exclusão.

**Produtos.** Simples ou com grade gerada por combinação; SKU automático; custo, preço, estoque mínimo; até 8 fotos; inativação.

**Estoque.** Saldos com filtros, entrada (com custo e fornecedor), saída e ajuste por contagem (recusado se o saldo mudou desde a abertura da tela); histórico com saldo antes/depois.

**Financeiro.** Contas a pagar e despesas à vista, pagamentos parciais, estornos e cancelamento; recebimentos com vínculo; fluxo de caixa por dia e forma.

**Relatórios.** Vendas, mais vendidos, estoque valorizado, inadimplência (somente com vencimento acordado) e previsão de 30/60/90 dias; CSV e impressão.

**Configurações.** Dados da loja, estoque mínimo padrão, categorias e marcas, senha e registro de atividades.

## Códigos de erro principais
`ESTOQUE_INSUFICIENTE`, `PAGAMENTO_DIVERGENTE`, `CLIENTE_OBRIGATORIO`, `RECEBIMENTO_EXCEDE_SALDO`, `NADA_RECEBIDO`, `VENDA_JA_CANCELADA`, `JA_ESTORNADO`, `OPERACAO_DUPLICADA`, `SALDO_DESATUALIZADO`, `MUITAS_TENTATIVAS`.
