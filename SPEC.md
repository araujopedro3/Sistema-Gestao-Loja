# Especificação — Sistema de Gestão para Loja de Roupas

## 1. Objetivo e escopo inicial
Desenvolver um sistema web de gestão para uma loja de roupas específica, inicialmente com um único usuário administrador. As vendas serão lançadas manualmente. A arquitetura deve permitir evolução futura, mas não implementar multiempresa ou múltiplos perfis sem necessidade aprovada.

## 2. Módulos
1. Dashboard: resumo de vendas, recebimentos, valores a receber, despesas e estoque baixo.
2. Produtos: cadastro de produtos, categorias, marcas, custo, preço de venda e imagens.
3. Variações: tamanhos, cores e modelos; cada combinação vendável deve ter SKU e estoque próprios.
4. Estoque: entradas, saídas, ajustes e histórico de movimentações.
5. Clientes: cadastro e histórico de compras e débitos.
6. Vendas: lançamento manual de itens, quantidades, descontos e formas de pagamento.
7. Caderneta/fiado: controle de débitos e pagamentos parciais sem parcelas fixas.
8. Financeiro: contas a pagar, despesas, recebimentos e fluxo de caixa.
9. Relatórios: vendas por período, produtos mais vendidos, estoque e inadimplência quando houver vencimento definido.
10. Configurações: dados da loja e preferências básicas.

## 3. Regras de produtos e estoque
- Produtos podem ser simples ou possuir variações.
- Tamanho/cor/modelo devem ser representados de forma que cada variação tenha estoque independente.
- Registrar SKU, nome, categoria, marca, custo, preço de venda e estoque mínimo, conforme aplicável.
- Toda movimentação de estoque deve possuir tipo, quantidade, data, motivo e referência à operação de origem.
- Não permitir estoque negativo por padrão.
- Não alterar o histórico de uma venda quando o preço ou custo atual do produto mudar.

## 4. Regras de vendas
- Registrar venda manualmente, selecionando produto/variação e quantidade.
- Permitir desconto, cliente opcional quando a forma de pagamento permitir, e formas como dinheiro, Pix, débito, crédito e fiado.
- Ao confirmar uma venda, validar e baixar o estoque dentro de uma transação.
- Guardar preço unitário e custo unitário como fotografia histórica no item da venda.
- Venda confirmada não deve ser apagada diretamente. Cancelamentos devem gerar estornos rastreáveis de estoque e financeiro.
- Evitar confirmação duplicada da mesma operação.

## 5. Caderneta / fiado
- Uma venda fiado gera um débito associado ao cliente.
- Permitir pagamentos parciais, sem exigir parcelas fixas.
- Mostrar saldo devedor e histórico de lançamentos e pagamentos.
- Não aceitar recebimento acima do saldo em aberto sem uma regra explícita para crédito/adiantamento.
- Não marcar automaticamente todo débito como atrasado: só calcular atraso quando existir vencimento acordado.
- Preservar histórico; não sobrescrever lançamentos financeiros anteriores.
- (Aprovado em 25/11/2026) Em cada compra fiado o administrador marca **Recebi**, com valor e data, ou **Não recebi**. Cancelar uma venda fiado já paga não exige etapa prévia: o valor recebido daquela venda é estornado automaticamente, com histórico.

### 5.1 PDV, crediário e limite (aprovado em 26/11/2026)
- Tipos de venda: **À vista**, **Fiado** e **Parcelado**. Venda somente por unidade (quantidades inteiras).
- **Parcelado = crediário da própria loja, sem juros**: entrada opcional; o restante é dividido em parcelas mensais (1 a 24) com vencimento; centavos que sobram ficam na 1ª parcela. Cada parcela é uma conta a receber com status aberto, pago (quitado) ou atrasado; aceita pagamento total ou parcial. Parcelamento da maquininha continua sendo "Crédito".
- **Limite de fiado no cadastro do cliente** (opcional): soma do que o cliente já deve em fiado + parcelado mais a nova compra a prazo não pode passar do limite; a venda é recusada com mensagem clara.
- Preço por item pode ser alterado no caixa somente com confirmação; o preço de tabela fica registrado no item e no registro de atividades. Preço R$ 0,00 só como **bonificação** (brinde), marcada explicitamente, identificada no cupom e registrada (decisão de 26/11/2026).
- Pagamento recebido sem indicar a compra **abate do total devedor**, quitando primeiro o que vence antes (fiado sem vencimento conta pela data da compra). O botão "Recebi" de uma compra específica continua disponível (decisão de 26/11/2026).
- Cupom não fiscal (sem nota fiscal) com dados da loja, nº, data, itens, total, forma de pagamento, valor entregue e troco; imprimível e salvável em PDF.
- O caixa continua vendendo se o sistema (servidor) parar de responder: as operações ficam numa fila local do navegador e são enviadas em ordem, sem duplicar, quando a conexão voltar. O banco MySQL continua sendo a única fonte de verdade.
- Exportação de todos os dados em JSON para conferência; a recuperação oficial continua sendo o backup cifrado (§8).
- A data da venda continua editável (venda retroativa, ex.: lançar vendas do papel), por decisão do proprietário em 26/11/2026. A data em que a venda foi lançada no sistema fica registrada e aparece no detalhe quando difere.

## 6. Financeiro
- Diferenciar valor vendido, valor efetivamente recebido e valor ainda a receber.
- Registrar despesas e contas a pagar, incluindo pagamentos parciais.
- Todo recebimento deve possuir data, valor, meio de pagamento e vínculo com a dívida/venda correspondente.
- Usar transações e regras de consistência para impedir divergências entre saldo e lançamentos.

## 7. Dashboard e relatórios
Exibir separadamente:
- Total de vendas no período.
- Total recebido no período.
- Total em aberto a receber.
- Despesas e contas pagas.
- Estimativa de resultado bruto, deixando claro o critério de cálculo.
- Produtos com estoque baixo.
- Histórico e filtros por período.

Previsões devem ser simples e baseadas em histórico disponível (por exemplo, 30/60/90 dias). Não implementar machine learning no MVP.

## 8. Segurança e qualidade
- Autenticação de administrador.
- Senhas armazenadas com hash seguro (BCrypt ou Argon2).
- Validar dados no backend; nunca confiar apenas na validação do frontend.
- Proteger endpoints e credenciais.
- Usar HTTPS em produção.
- Criar backups automáticos e testar restauração antes de armazenar dados reais.
- Registrar operações importantes para auditoria.
- Usar `BigDecimal` no Java e `DECIMAL(15,2)` no MySQL para valores monetários.
- Usar transações nas operações de venda, recebimento, cancelamento e estoque.
- Criar testes unitários e de integração para regras financeiras e de estoque.

## 9. Arquitetura e tecnologias
- Monólito modular; não usar microserviços no MVP.
- Backend: Java 21, Spring Boot 3, Spring Security, Spring Data JPA, Bean Validation, Maven.
- Banco: MySQL 8; migrações com Flyway.
- Frontend: React, TypeScript, Vite e Tailwind CSS.
- Testes: JUnit, Mockito e Playwright conforme aplicável.
- Organizar backend por domínio: produto, estoque, cliente, venda, financeiro, fornecedor, dashboard e relatório.
- Controllers devem orquestrar HTTP; regras de negócio ficam nos services/domínio.

## 10. Modelo de dados inicial (a validar no desenho técnico)
Entidades/tabelas candidatas:
- usuario, loja, categoria, produto, variacao_produto
- movimentacao_estoque
- cliente, fornecedor
- venda, item_venda, pagamento_venda
- conta_receber, lancamento_caderneta, recebimento, alocacao_recebimento
- conta_pagar, pagamento_realizado
- auditoria

O Claude Code deve revisar relacionamentos, cardinalidades, restrições e índices antes de criar migrações. Não criar tabelas redundantes apenas para seguir esta lista.

## 11. Critérios mínimos de aceite
1. Uma variação não compartilha estoque com outra.
2. Venda confirmada baixa o estoque uma única vez.
3. Venda acima do estoque disponível é recusada.
4. Venda fiado cria débito para o cliente.
5. Recebimento parcial reduz o saldo em aberto corretamente.
6. Recebimento não pode exceder a dívida sem regra explícita.
7. Cancelamento gera estorno e preserva o histórico.
8. Alteração do preço do produto não altera vendas antigas.
9. Dashboard distingue vendas, recebimentos e valores a receber.
10. Operações concorrentes não podem vender mais unidades do que existem.

## 12. Fora do escopo inicial
- Aplicativo mobile nativo.
- Integração automática com maquininha, banco ou emissão fiscal.
- Inteligência artificial e previsão avançada.
- Multiempresa e múltiplas lojas.
- Múltiplos usuários e permissões complexas.

Qualquer inclusão nesses itens deve ser discutida antes da implementação.
