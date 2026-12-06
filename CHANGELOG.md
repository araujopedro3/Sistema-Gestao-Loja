# Changelog

Da mais recente para a mais antiga.

## Não lançado
- Instruções (LEIA-ME do instalador, documentação e mensagem final do instalador) mostram os comandos com `powershell -ExecutionPolicy Bypass -File`, porque o Windows bloqueia scripts digitados direto no PowerShell.

## 0.4.6 — 2026-12-05
- Teste de restauração do backup automático todo mês (tarefa "Loja Roupas - Teste mensal", conferida diariamente às 10h; repete no dia seguinte se falhar).
- Aviso por e-mail (Gmail com senha de app, cifrada pelo Windows): resultado de cada teste mensal (OK ou FALHOU) e falhas do backup diário. Configuração por `scripts\configurar-email.ps1`, que envia um e-mail de teste.

## 0.4.5 — 2026-12-05
- Nome da loja configurável: definido na instalação (`-NomeLoja`, guardado em `config\loja.json`) e exibido na tela de entrada, na aba do navegador, no aplicativo (manifesto gerado pelo servidor), nos atalhos do Windows e nos alertas de backup. Padrão "Loja de Roupas". Instalações anteriores mantêm o nome do atalho existente ao atualizar.
- Preparação para repositório público: licença MIT, `SECURITY.md`, documentação sem dados de instalações reais e relatório de auditoria mantido fora do repositório.
- Sistema de demonstração para apresentações (`scripts\demonstracao.ps1`): banco próprio `loja_demonstracao`, porta 8082, dados fictícios criados pela API (18 produtos, 10 clientes, cerca de 58 vendas em 30 dias, fiado atrasado, crediário, fornecedores e contas a pagar). Recriado sozinho no primeiro uso de cada dia; não toca na instalação da loja nem nos backups.

## 0.4.4 — 2026-12-05
- Indicador de conexão só com o ícone, ao lado do nome da loja (menu lateral e topo no celular): verde conectado, âmbar sem conexão. Um número no canto mostra vendas aguardando envio (âmbar) ou com erro (vermelho); o texto completo aparece ao passar o mouse e é lido por leitores de tela.

## 0.4.3 — 2026-12-04
- Logo só com o cabide, sem a letra "C": ícone do navegador, aplicativo (PWA), tela de login, menu lateral e atalhos do Windows (`icone.ico`).

### Também nesta versão
- Teste de ponta a ponta "conta a pagar com pagamento parcial" espera a janela de lançamento fechar antes de buscar (falhava por tempo; o sistema não mudou).
- `docs/STATUS.md` atualizado com a revalidação de 04/12/2026.

## 0.4.2 — 2026-11-27
- Tela de login: o furo e o fio decorativos da "etiqueta", que apareciam soltos fora do cartão, foram trocados pelo ícone da loja.

## 0.4.1 — 2026-11-27
- Nome da loja e ícone próprio (cabide com a inicial, nas cores do sistema) nos atalhos do Windows, na aba do navegador, no aplicativo (PWA) e na tela de login. A atualização remove os atalhos com o nome antigo.

## 0.4.0 — 2026-11-27 (versão para a instalação na loja)
PDV completo, modo sem conexão, PWA, crediário, limite de fiado, bonificação, exportação JSON, e as correções da auditoria completa de segurança e robustez.

### Robustez (branch `robustez`, a partir da auditoria de 26/11/2026)
- Tomcat, Jackson e Log4j atualizados para versões sem CVEs conhecidas.
- Exportação JSON em fluxo: 1,47 milhão de linhas em 16,6 s com 512 MB de memória (antes travava o sistema).
- Banco de dados fora do ar: resposta 503 em 8 s e venda mantida na fila do caixa (antes, 500 depois de 30 s e venda marcada como recusada).
- Atualização que falha volta sozinha para a versão e os dados anteriores.

### PDV (branch `pdv`, aguardando aprovação)
- Caixa com À vista / Fiado / **Parcelado** (crediário sem juros, entrada opcional, parcelas com vencimento), atalhos F3/Enter/F9, preço editável com confirmação, cadastro rápido de produto, bloqueio de produto sem estoque, troco registrado.
- **Limite de fiado** no cadastro do cliente (fiado + parcelado).
- Cupom não fiscal com troco e parcelas; "Salvar PDF".
- **Fila offline** (IndexedDB) para vendas, cancelamentos, recebimentos e movimentações, com indicador de conexão/pendências, tela Sincronização e reenvio idempotente; busca na cópia local de produtos e clientes.
- **PWA** instalável que abre sem conexão.
- Painel com "Quem mais deve"; caderneta com parcelas e atraso.
- Exportação de todos os dados em JSON; dados de exemplo para teste (somente com `APP_DEMO_HABILITADO`).
- Correção: consultas deixavam de rodar quando o Windows ficava sem internet, mesmo com o servidor local ativo.
- Correções das revisões de QA/segurança/código: fila não envia evento descartado nem trava em erro 500; preço visto vale em venda offline; hora do caixa com fuso e limite de 30 dias; operações sem login confirmado aguardam conferência; quantidade "1,5" não vira 15; exportação sem IP.
- Bonificação (preço R$ 0,00 só como brinde marcado) e pagamento geral da caderneta sempre abatendo do total, quitando primeiro o que vence antes.
- Migração **V3** (`conta_receber` com parcelas, `limite_fiado`, `preco_tabela`, `valor_entregue`).

- Instalador completo para outro computador (`instalador\INSTALAR.bat` + `scripts\montar-instalador.ps1`): leva Java 21, MySQL 8 portátil (com as bibliotecas do Visual C++) e rclone; conecta o Google Drive se o `rclone.conf` estiver ao lado e o apaga depois; computador de teste grava os backups em `BACKUPS/Sistema-Loja-Teste`.
- Backup no Google Drive com escopo restrito `drive.file`: o rclone só enxerga os arquivos que ele mesmo criou (sem acesso ao restante do Drive); autorização antiga revogada.

## 0.3.0 — 2026-11-25 (não publicado)
- Backup profissional: exportação consistente, pacote com manifesto e hashes, AES-256-GCM, envio ao Google Drive via rclone com conferência de hash e download de verificação, semanais e mensais, retenção 7/4/6 aplicada somente após confirmação, trava contra execução simultânea, registros JSON, estado visível no sistema e alerta por webhook.
- Ferramenta de recuperação (`testar-restauracao`, `restaurar`) independente do servidor original; cópia local cifrada antes de atualizar.
- Removido o backup anterior (sem criptografia, sem confirmação externa).
- Produtos: valor em mercadoria e lucro ao vender todo o estoque.

## 0.2.0 — 2026-11-25 (não publicado)
- Caderneta: botões **Recebi** (com data) e **Não recebi** em cada compra fiado.
- Cancelar venda fiado já paga deixou de ser bloqueado; devolve somente a parte daquela venda (migração V2).
- Instalador para o computador da loja (Windows, sem Docker): banco próprio, início automático, backup diário, restauração e atualização.

## 0.1.0 — 2026-11-25 (MVP, não publicado)
### Adicionado
- Autenticação do administrador por sessão (BCrypt, CSRF, limite de tentativas, troca de senha) e registro de atividades.
- Produtos simples e com variações (tamanho, cor, modelo), SKU, categorias, marcas e fotos.
- Estoque por variação: entradas, saídas, ajustes por contagem e histórico completo.
- Clientes, fornecedores e histórico de compras.
- Vendas com descontos, pagamento dividido, venda retroativa, comprovante imprimível e cancelamento com estornos.
- Caderneta: débitos, recebimentos parciais, vencimento opcional, estornos e livro-razão por cliente.
- Contas a pagar, despesas, pagamentos parciais, estornos, recebimentos e fluxo de caixa.
- Painel inicial, relatórios (vendas, mais vendidos, estoque, inadimplência, previsão simples) e exportação CSV.
- Implantação por Docker Compose com HTTPS (Caddy), backup diário e teste de restauração.

### Corrigido nas revisões internas
- **QA:** leitura de código de barras quando um SKU é prefixo de outro; venda retroagindo na virada do dia; vencimentos e recebimentos com datas incoerentes; diferença de centavo em "mais vendidos"; contagem de estoque baixo; perda do carrinho; números fracionados truncados; textos só com espaços Unicode.
- **Segurança:** login concorrente podia desfazer troca de senha; corpo JSON sem limite; bloqueio de login por rede inteira; CPF no log do Hibernate; decodificação de fotos sem limite de concorrência; sessão renovada ao trocar a senha.
- **E2E:** "Sair" não voltava para a tela de login.

## Estrutura inicial
- Agentes, skills e documentos de planejamento.
