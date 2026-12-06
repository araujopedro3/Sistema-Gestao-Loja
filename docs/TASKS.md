# Backlog e acompanhamento

Status: `TODO`, `IN_PROGRESS`, `BLOCKED`, `DONE` (implementada e validada por testes executados).

| Tarefa | SPEC | Status | Evidência |
|---|---|---|---|
| Infraestrutura local, wrapper Maven, banco isolado | §9 | DONE | `scripts/dev-db.ps1`, build |
| Migração V1 e restrições no banco | §3–6, §10 | DONE | `ddl-auto=validate` + suíte |
| Login, CSRF, sessões, limite de tentativas | §8 | DONE | `AutenticacaoApiTest`, `LimitadorDeLoginTest`, `AutenticacaoServiceTest` |
| Auditoria | §8 | DONE | `AutenticacaoApiTest` |
| Produtos, variações, fotos | §2–3 | DONE | `ProdutoApiTest`, E2E |
| Estoque e histórico | §3 | DONE | `EstoqueApiTest`, E2E |
| Vendas e cancelamento | §4 | DONE | `VendaApiTest`, E2E |
| Caderneta | §5 | DONE | `CadernetaApiTest`, E2E |
| Contas a pagar e caixa | §6 | DONE | `FinanceiroApiTest`, E2E |
| Dashboard, relatórios e previsão | §7 | DONE | `DashboardERelatoriosApiTest` |
| Concorrência e idempotência | §4, §11 | DONE | `ConcorrenciaTest` (10 casos) |
| Interface responsiva | §2 | DONE | E2E: 22 telas em 1366 px e 375 px, sem erro e sem rolagem horizontal |
| Correções das revisões de QA e segurança | — | DONE | `RegressaoQaApiTest`, E2E |
| Backup e teste de restauração | §8 | DONE | executados (PowerShell e bash) |
| Recebi/Não recebi e cancelamento direto do fiado | §5 | DONE | `CadernetaApiTest`, `VendaApiTest`, `ConcorrenciaTest`, E2E |
| Instalador do computador da loja | §8 | DONE | instalação, login, backup, restauração, parada, atualização e tarefa agendada executados em pasta de teste |
| Instalar no computador da loja | — | BLOCKED | executar no computador definitivo |
| Backup cifrado (rclone), retenção 7/4/6, alertas e recuperação | §8 | DONE (local) | 28 testes JUnit com MySQL e rclone reais (remote local) + fluxo da loja em pasta de teste |
| Backup com Google Drive real | §8 | DONE | backup e teste de restauração executados em 25/11/2026 (`loja_20261125_234825.lbk`) |
| PDV: tipos de venda, atalhos, preço alterado, cadastro rápido, troco | §4, §5.1 | DONE (branch `pdv`) | `PdvApiTest`, `pdv.test.ts`, E2E `pdv.spec.ts` |
| Crediário sem juros e limite de fiado | §5.1 | DONE (branch `pdv`) | `PdvApiTest`, `ParcelasTest`, E2E |
| Fila offline, indicador e sincronização idempotente | §5.1 | DONE (branch `pdv`) | `fila.test.ts`, `PdvApiTest.reenviar…`, E2E "sem conexão" |
| PWA | §5.1 | DONE (branch `pdv`) | E2E "PWA" |
| Exportação JSON e dados de exemplo | §5.1 | DONE (branch `pdv`) | `PdvApiTest.exportacao…`, verificação manual automatizada |
| Bloquear edição da data da venda | — | DESCARTADA | proprietário decidiu manter editável (26/11/2026) |
| Testes manuais do PDV pelo proprietário | — | TODO | `docs/TESTE-PDV.md` |
| Auditoria completa (relatório mantido fora do repositório) | — | DONE | 3 agentes + ferramentas; nenhum risco crítico |
| A2 bibliotecas com CVEs (Tomcat/Jackson/Log4j) | §8 | DONE (branch `robustez`) | OSV-Scanner após a troca; suíte 221/221 |
| A1 exportação em fluxo | — | DONE (branch `robustez`) | 200 mil vendas, -Xmx512m: 200 OK em 16,6 s |
| M3 banco fora do ar → 503 | — | DONE (branch `robustez`) | MySQL descartável derrubado: 503 em 8 s, volta normal |
| M2 volta automática da atualização | — | DONE (branch `robustez`) | instalação descartável com migração quebrada |
| Migração para Spring Boot 4 | — | TODO | planejar |
| Itens restantes da auditoria (seção 5.2/5.3) | — | TODO | ver relatório da auditoria |
| Importar caderneta de papel | — | TODO | adiada pelo proprietário |
| Nome da loja configurável na instalação | — | DONE (branch `publico`) | `AutenticacaoApiTest.nomeDaLoja…`, E2E "tela de entrada…", teste isolado do instalador |
| Teste mensal automático e aviso por e-mail | — | DONE (0.4.6) | teste isolado com SMTP falso; envio real depende da senha de app |
| Preparar repositório público (MIT, SECURITY.md, docs sem dados reais) | — | DONE (branch `publico`) | varredura de segredos e dados pessoais |
| Imagens Docker e Caddy (alternativa em servidor) | — | TODO | não necessárias para a instalação local; não executadas |

## Critérios de aceite (SPEC §11)
| # | Critério | Teste |
|---|---|---|
| 1 | Variação com estoque próprio | `ProdutoApiTest.criaProdutoComVariacoesDeEstoqueIndependente` |
| 2 | Baixa única | `VendaApiTest.confirmacaoDuplicada…`, `ConcorrenciaTest.cliqueDuplo…` |
| 3 | Recusa acima do estoque | `VendaApiTest.recusaVendaAcimaDoEstoque…` |
| 4 | Fiado cria débito | `CadernetaApiTest.vendaFiadoCriaDebito…` |
| 5 | Recebimento parcial | `CadernetaApiTest.recebimentoParcial…` |
| 6 | Não excede a dívida | `CadernetaApiTest.recebimentoNaoPodeExceder…`, `ConcorrenciaTest.recebimentosConcorrentes…` |
| 7 | Cancelamento com estorno | `VendaApiTest.cancelamentoEstorna…` |
| 8 | Preço novo não altera venda antiga | `VendaApiTest.mudancaDePreco…` |
| 9 | Vendas × recebimentos × a receber | `DashboardERelatoriosApiTest.dashboardDistingue…` |
| 10 | Sem venda acima do estoque em concorrência | `ConcorrenciaTest.vendasConcorrentes…` |
