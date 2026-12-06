# Arquitetura

Monólito modular. Um processo Spring Boot expõe `/api/**` e serve o frontend compilado (mesma origem, sem CORS).

```
Computador da loja: Navegador ──127.0.0.1──> Spring Boot ──> MySQL próprio (3308)
Servidor (opcional): Navegador (React) ──HTTPS──> Caddy ──> Spring Boot (API + arquivos estáticos) ──> MySQL 8
                                                └─> pasta de fotos            └─> backup diário
```

## Backend (`br.com.lojaderoupas`)
| Pacote | Responsabilidade |
|---|---|
| `produto` | produtos, variações, categorias/marcas, fotos |
| `estoque` | único ponto que altera saldo; movimentações imutáveis |
| `cliente`, `fornecedor` | cadastros |
| `venda` | confirmação e cancelamento |
| `financeiro` | caderneta, recebimentos, contas a pagar, caixa |
| `dashboard`, `relatorio` | consultas agregadas |
| `loja` | configurações |
| `security` | login, sessões, limite de tentativas |
| `shared` | erros, idempotência, datas, moeda, paginação, auditoria |

- **Escrita:** JPA, regras nos services, transação por operação completa.
- **Leitura:** `JdbcClient` com SQL constante e parâmetros, devolvendo DTOs (records). Entidades não saem da API.
- `produto` e `estoque` conhecem um ao outro: o cadastro gera a entrada inicial e o estoque bloqueia a variação.

## Integridade
1. **Bloqueio pessimista** em ordem fixa: venda → cliente → variações (por id) → contas a receber. Isolamento `READ COMMITTED`.
2. **Idempotência:** `Idempotency-Key` gravada na mesma transação da operação; repetir devolve o mesmo resultado, e dados diferentes geram 409.
3. **Banco como última barreira:** `CHECK` de saldo ≥ 0, `saldo_posterior = saldo_anterior + quantidade`, total da venda, status × saldo; `UNIQUE` de baixa/estorno por item, de estorno por parte recebida e por pagamento; FKs sem cascata.
4. **Histórico imutável:** `item_venda` guarda nome, preço e custo; recebimentos, pagamentos, movimentações e caderneta só recebem inserções; correções são estornos.

## Modelo financeiro
- Venda = partes recebidas (`recebimento`, origem VENDA) + parte fiado (`conta_receber`). A soma é sempre igual ao total.
- Recebimento da caderneta → `alocacao_recebimento` → dívidas (mais antigas primeiro, ou a escolhida).
- `lancamento_caderneta` é o livro-razão por cliente; deve coincidir com a soma dos saldos.
- Despesa à vista = `conta_pagar` já quitada por um `pagamento_realizado`.

## API
JSON; datas ISO no horário de Brasília; dinheiro com até 2 casas. Erros: `{status, codigo, mensagem, campos?}` — 400 validação, 401 sessão, 403 CSRF, 404, 409 conflito, 422 regra de negócio, 429 tentativas. Listas: `{itens, total, pagina, tamanho}`.

## Segurança
Sessão em cookie `HttpOnly`/`SameSite=Strict` (`Secure` em produção), CSRF por cookie + cabeçalho, BCrypt, renovação de sessão no login e na troca de senha, limite por rede + e-mail, CSP restritiva, limites de corpo, fotos recodificadas, mensagens de erro sem detalhes internos.

## Caixa sem conexão (PWA + fila)
```
Tela → executar(evento UUID) → IndexedDB (fila: pendente/enviado/erro/descartado) → HttpSyncAdapter → POST /api/... (Idempotency-Key = UUID)
                                    ↑ cópia local: GET /api/pdv/catalogo (produtos, preços, estoque, clientes)
```
- `services/offline/`: `armazenamento` (repositório IndexedDB/memória), `sync` (`SyncAdapter`: HTTP e mock), `fila` (ordem, um envio por vez com Web Locks, para no primeiro "sem conexão"), `conexao` (situação do servidor), `catalogo` (busca local).
- Service worker (`public/sw.js`) guarda só a casca do app; nunca respostas da API.
- O servidor continua sendo a fonte de verdade: tudo é revalidado no envio (estoque, limite, datas).

## Frontend
`services` (API, formatos, cálculos em centavos), `hooks`, `components`, `layouts`, `pages`. TanStack Query para dados do servidor; sem regra de negócio definitiva na tela. Tabelas viram blocos rotulados no celular.
