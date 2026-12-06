# Registro de decisões técnicas

## Herdadas do SPEC
Monólito modular; Java 21 + Spring Boot 3; MySQL 8 + Flyway; React + TypeScript + Vite + Tailwind; um único administrador.

## 2026-11-25
**D1 — Sem tabela `pagamento_venda`.** Seria redundante: a composição do pagamento é `recebimento` (dinheiro que entrou) + `conta_receber` (fiado). Uma só fonte de verdade.

**D2 — Produto simples tem uma variação sem atributos.** Estoque, venda e relatórios tratam tudo como variação. Atributos ausentes são `''` para que a unicidade da combinação funcione.

**D3 — Bloqueio pessimista + READ COMMITTED.** Venda perdida por conflito otimista seria pior para o balcão. Ordem fixa de bloqueio evita deadlock; conflitos residuais são repetidos (operações idempotentes) ou devolvem 409.

**D4 — (substituída por D17) Cancelar venda fiado com recebimento exige estorno antes.** O SPEC não define. A opção escolhida é explícita e rastreável: um recebimento pode ter abatido várias vendas, e um estorno parcial automático seria ambíguo.

**D5 — Recebimento feito na venda só é estornado pelo cancelamento da venda.** Estornar isoladamente deixaria a venda sem pagamento.

**D6 — Fiado abate da compra mais antiga para a mais nova**, salvo se o usuário escolher a dívida. Recebimento não pode ser anterior à compra; vencimento não pode ser anterior à venda.

**D7 — Cartão entra no caixa pelo valor cheio, na data da venda.** Sem integração com maquininha (fora do escopo).

**D8 — Valor de conta a pagar não é editável.** Corrige-se cancelando e lançando outra; pagamentos se corrigem por estorno.

**D9 — Resultado bruto = vendas confirmadas − custo das peças na data da venda.** Despesas não entram (compras de mercadoria contariam duas vezes). Estornos contam no dia em que ocorrem; vendas canceladas saem do período da venda.

**D10 — Sessão no servidor, não JWT.** Uma origem e um usuário: permite logout e revogação imediatos e não expõe token ao JavaScript.

**D11 — Sem Testcontainers.** A máquina não executa Docker. Os testes usam MySQL real em instância isolada, configurável por `TEST_DB_URL`, com trava que só permite limpar schemas `*_test`.

**D12 — Gráfico próprio em SVG.** Um único gráfico não justifica uma biblioteca; mantém CSP e tamanho. Cores verificadas para daltonismo; há tabela alternativa.

**D13 — Banco de desenvolvimento na porta 3307**, isolado do MySQL da máquina.

**D14 — Repositório Git iniciado localmente** (branch `desenvolvimento-mvp`), sem remoto.

**D15 — Datas aceitas entre 2000 e 2100 e JSON estrito** (fração não vira inteiro), após achados de QA.

**D17 — Fiado simplificado (decisão do proprietário).** O admin marca Recebi/Não recebi por compra e cancela sem etapa prévia. Por trás, cada parte recebida (`alocacao_recebimento`) pode ser devolvida uma única vez, garantido por `UNIQUE (estorna_alocacao_id)`. Estornos contam no caixa no dia em que ocorrem.

**D18 — Instalação no computador da loja, sem Docker (decisão do proprietário).** Perfil `loja`: escuta só em 127.0.0.1 e, por isso, não exige HTTPS (o tráfego não passa pela rede). Banco MySQL próprio em pasta do usuário, porta 3308, senhas aleatórias e permissões restritas. Acesso pelo celular ou por outro computador exigiria o perfil `prod` com HTTPS. WSL/Docker não foram instalados por não serem mais necessários.

**D19 — Backup implementado em Java dentro do próprio .jar (ferramenta de linha de comando).** Roda igual no Windows da loja, em VPS Linux e em contêiner; não depende de cron, root, bash ou PowerShell para a lógica; é testado com JUnit contra MySQL e rclone reais. Os scripts de cada ambiente só chamam a ferramenta.

**D20 — Criptografia AES-256-GCM em blocos (STREAM) com chave aleatória de 256 bits em arquivo.** Biblioteca padrão do Java (sem dependências novas); autenticada; detecta truncamento e reordenação; não exige carregar o arquivo inteiro na memória. Chave em arquivo (e cópia offline) em vez de senha memorizada: evita senhas fracas. Alternativas: `rclone crypt` (a chave ficaria no mesmo rclone.conf do token) e `age` (dependência externa).

**D21 — Confirmação do backup externo = hash MD5 do Google Drive igual ao local + download e decifragem completa.** Upload com nome `.parcial` e renomeação só após conferência; retenção somente depois disso; a cópia mais recente nunca é apagada.

**D22 — Fotos cifradas individualmente em `Arquivos/` e enviadas uma vez**, referenciadas pelo manifesto de cada backup (com SHA-256). Evita reenviar todas as fotos a cada backup. `Arquivos/` não é podada (as fotos só crescem).

**D23 — Política 02:00 (America/Sao_Paulo), 7/4/6**, conforme pedido do proprietário, substituindo a política anterior (8h/12h/18h com Google Drive para computador). Semanais e mensais recuperam o dia perdido quando o computador estava desligado.

**D24 — Offline: fila local de segurança, não banco paralelo (decisão do proprietário, opção A, 26/11/2026).** O servidor roda no próprio PC da loja; queda de internet não afeta as vendas. Para queda do *servidor*, as operações (venda, cancelamento, recebimento, movimentação de estoque) viram eventos com UUID gravados no IndexedDB antes do envio e são enviados em ordem com o UUID como `Idempotency-Key`. As regras de estoque e financeiro continuam só no backend; o navegador não é fonte de verdade. Alternativa recusada: offline-first com IndexedDB como banco principal (duplicaria regras e criaria duas verdades).

**D25 — IndexedDB sem biblioteca.** Um repositório de ~100 linhas (`ArmazenamentoIndexedDb`) com versão em memória para testes. Dexie não foi adicionado: o uso é pequeno (duas "tabelas") e evita dependência nova.

**D26 — `networkMode: 'always'` no TanStack Query.** O padrão pausava todas as consultas quando o Windows ficava sem internet (`navigator.onLine = false`), mesmo com o servidor local funcionando.

**D27 — Data de operações que chegam atrasadas pela fila.** A venda/recebimento leva `registradoNoCaixaEm` (hora do caixa) no corpo desde a criação — o UUID e o corpo não mudam entre tentativas. O servidor só usa esse momento se ele for mais de 2 minutos anterior ao recebimento; no envio imediato vale o relógio do servidor (como antes).

**D28 — Crediário modelado como parcelas em `conta_receber`** (`tipo`, `parcela`, `total_parcelas`), reaproveitando recebimentos parciais, alocações, estornos e o livro-razão da caderneta. Um único lançamento `DEBITO_VENDA` por venda; cancelamento estorna todas as parcelas num único lançamento.

**D29 — Exportação JSON sem importação.** A importação criaria um segundo caminho de restauração, sem os testes e as travas do backup cifrado. A exportação usa `REPEATABLE READ` (instantâneo coerente) e omite a senha e as chaves de idempotência.

**D30 — Dados de exemplo pela própria API, só com `APP_DEMO_HABILITADO=true` e banco sem produtos.** Passam pelas mesmas regras e transações; nomes com "(exemplo)". Desligado por padrão; ligado só pelos scripts de teste/desenvolvimento.

**D31 — Sessão lembrada no navegador por até 8 h para o modo sem conexão.** Sem servidor não há como validar a sessão; o caixa mostra só a cópia local (produtos e clientes) e grava na fila. A cópia é apagada ao sair; o que não foi enviado é mantido.

**D32 — Correções das revisões de QA, segurança e código (26/11/2026).** Fila relê cada evento antes de enviar (descarte durante o envio é respeitado); erro 500 repetido vira "erro" após 3 tentativas; evento gravado durante um envio sai na mesma chamada; mesma chave com outro conteúdo é recusada. `registradoNoCaixaEm` passa a ser instante com fuso, aceito até 30 dias e auditado. Venda atrasada usa o preço visto pelo caixa (`precoVisto`). Operações criadas sem sessão validada aguardam confirmação. Exportação sem IP e com aviso de dados pessoais; demo proibido nos perfis `loja`/`prod`; troco ≤ R$ 2.000; 1º vencimento ≤ 1 ano; forma de pagamento não se repete. Em aberto (decisão do proprietário): ordem de abatimento na caderneta (hoje: venda mais antiga primeiro, mesmo que outra dívida esteja vencida) e permitir preço R$ 0,00.

**D33 — Abatimento pelo total e bonificação (decisões do proprietário, 26/11/2026).** Pagamento geral abate do total devido; por trás, quita primeiro o que vence antes (fiado sem vencimento = data da compra), sempre entre compras feitas até a data do pagamento. O seletor "Abater de" saiu da tela; "Recebi" por compra continua. Preço zero só com `bonificacao: true` no item (sem desconto; auditoria `BONIFICACAO_NA_VENDA`); preço zero comum é recusado (`PRECO_ZERO`).

**D34 — Data da venda continua editável (decisão do proprietário, 26/11/2026).** Mantida a venda retroativa existente; o momento real de lançamento (`criado_em`) é preservado e exibido quando difere.

**D35 — Correções de robustez da auditoria (26/11/2026, branch `robustez`).**
- Versões de Tomcat (10.1.62), Jackson (2.22.4) e Log4j (2.25.5) fixadas no `pom.xml` enquanto o Spring Boot 3.5 (sem correções gratuitas) não é trocado pelo 4.x. Resta o spring-webmvc 6.2.19, com CVEs só em XsltView/SSE, que o sistema não usa.
- Exportação JSON gravada em fluxo, com cursor do MySQL e uma exportação por vez.
- Falha de conexão com o banco vira 503 `BANCO_INDISPONIVEL`, e o Hikari desiste em 8 s.
- O instalador desfaz sozinho uma atualização que não inicia: restaura a cópia local cifrada e o `.jar.anterior`.

**D16 — Rascunho da venda em `sessionStorage`,** incluindo a chave de idempotência, para sobreviver a recarga e sessão expirada sem risco de duplicar.

## 2026-12-05
**D36 — Nome da loja definido na instalação, não no cadastro.** O nome aparece antes do login (tela de entrada, aba, manifesto do PWA) e nos atalhos do Windows, então vem da configuração da instalação (`nomeLoja` em `config\loja.json` → variável `LOJA_NOME` → `app.loja.nome`), exposto em `GET /api/identidade` (público, só o nome) e no `/manifest.webmanifest` gerado pelo servidor. O frontend guarda o último nome no aparelho para o modo sem conexão. O cadastro da loja (Configurações) continua sendo o nome do menu e dos dados da loja. Na atualização de instalações antigas, o nome vem do atalho já existente, para nada mudar para quem usa.

**D37 — Repositório público.** Licença MIT. O relatório da auditoria (com detalhes da máquina e evidências) e o histórico operacional de instalações reais ficam fora do repositório. O repositório público é criado a partir de um único commit limpo; o repositório privado preserva o histórico completo.

**D38 — Teste mensal e aviso por e-mail nos scripts do Windows.** O e-mail é enviado pelo PowerShell (`Send-MailMessage`, SMTP do Gmail com TLS e senha de app), sem nova dependência no `.jar`. A senha fica cifrada por DPAPI do usuário do Windows em `config\email.json`, nunca em texto. A tarefa do teste é diária e o script decide se o teste do mês já passou: o módulo `ScheduledTasks` do PowerShell 5.1 não tem gatilho mensal, e assim o teste roda no próximo dia em que o computador for ligado e é repetido enquanto falhar. Endereços de e-mail não ficam no código (o repositório é público). Scripts com texto acentuado de e-mail são gravados em UTF-8 com BOM, exigência do PowerShell 5.1.
