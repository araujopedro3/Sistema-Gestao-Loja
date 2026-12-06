# Backup e recuperação

Este documento explica como os dados da loja são protegidos e como recuperá-los em **qualquer** computador ou servidor, inclusive se o original for perdido.

> **Para recuperar tudo você precisa de três coisas:** (1) acesso à conta Google usada para os backups, (2) a **chave de backup** e (3) este repositório (ou o arquivo `loja-roupas.jar`). Guarde a chave em um lugar separado: sem ela, os backups não podem ser lidos por ninguém, nem por você.

## 1. Como funciona

```
MySQL ──mysqldump──> banco.sql ─┐
                                ├─ ZIP + manifesto (SHA-256) ─ AES-256-GCM ─> loja_AAAAMMDD_HHMMSS.lbk ─rclone─> Google Drive
fotos dos produtos ─ AES-256-GCM (cada foto, uma vez) ─────────────────────────────────────────────rclone─> Google Drive/Arquivos
```

1. **Exportação consistente:** `mysqldump --single-transaction` lê um instantâneo das tabelas InnoDB sem bloquear as vendas. Também exporta rotinas, gatilhos, eventos e views, com `utf8mb4`. O arquivo só é aceito se terminar com a marca de conclusão do mysqldump.
2. **Pacote:** um ZIP com `banco.sql` e `manifesto.json`, que guarda o SHA-256 do banco e de cada foto, as versões e a data. O pacote é conferido logo depois de criado.
3. **Criptografia:** AES-256-GCM autenticado, em blocos de 1 MiB (construção STREAM). Qualquer alteração, corte ou troca de ordem é detectada. O pacote é decifrado de novo, como teste, antes do envio.
4. **Envio e confirmação:** o arquivo sobe com o nome `.parcial`. O MD5 calculado pelo Google Drive é comparado com o local e só então o arquivo é renomeado. Em seguida ele é **baixado de volta, decifrado e conferido**. Um backup só é considerado concluído depois disso.
5. **Fotos:** cada foto é cifrada e enviada uma única vez para `Arquivos/`, porque as fotos nunca mudam depois de gravadas. A presença e o tamanho de todas são confirmados a cada backup.
6. **Semanais e mensais:** são cópias feitas dentro do próprio Drive, com o hash conferido. Ficam em pastas próprias e têm retenção independente.
7. **Retenção:** só é aplicada **depois** de o novo backup ter sido confirmado. Mantém 7 diários, 4 semanais e 6 mensais, e nunca apaga a cópia mais recente.
8. **Registros e alertas:** cada etapa gera uma linha JSON. O sistema mostra uma faixa vermelha quando o último backup falhou ou tem mais de 36 horas, e um webhook opcional recebe as falhas.

### Estrutura no Google Drive
```
BACKUPS/Sistema-Loja/
├── Diarios/    loja_AAAAMMDD_HHMMSS.lbk (7 mais recentes)
├── Semanais/   cópia do backup de domingo (4)
├── Mensais/    cópia do primeiro backup de cada mês (6)
└── Arquivos/   <foto>.jpg.lbk (uma por foto, cifradas)
```

### Agendamento e fuso
| Política | Quando | Mantém |
|---|---|---|
| Diário | todos os dias às **02:00, horário de Brasília (America/Sao_Paulo)** | 7 |
| Semanal | domingo; se o domingo for perdido, no primeiro backup após 7 dias | 4 |
| Mensal | dia 1; se for perdido, no primeiro backup do mês | 6 |

- **Computador da loja:** o Agendador de Tarefas do Windows roda às 02:00. Se o PC estiver desligado nesse horário, o backup roda assim que ele for ligado.
- **VPS com Docker:** o serviço `backup` roda continuamente com o comando `agendador`, sem depender de cron.

Duas execuções ao mesmo tempo são impedidas por uma trava de arquivo.

## 2. Comandos da ferramenta
A ferramenta vem dentro do próprio `loja-roupas.jar`.

| Ambiente | Como chamar |
|---|---|
| Computador da loja | `C:\LojaRoupas\scripts\ferramenta-backup.ps1 <comando>` |
| Linux | `scripts/backup.sh <comando> --config /caminho/backup.properties` |
| Docker | `docker compose -f docker-compose.prod.yml run --rm backup <comando>` |
| Qualquer um | `java -Dloader.main=br.com.lojaderoupas.backup.FerramentaBackup -cp loja-roupas.jar org.springframework.boot.loader.launch.PropertiesLauncher <comando> --config backup.properties` |

| Comando | O que faz |
|---|---|
| `gerar-chave` | cria a chave (nunca substitui uma existente) |
| `mostrar-chave` | exibe a chave para você guardar a cópia de segurança |
| `verificar` | confere chave, rclone, remote, autenticação, pasta de destino, mysqldump e banco |
| `executar` | faz o backup agora |
| `copia-local` | cópia cifrada só neste computador (usada antes de atualizar) |
| `listar` | lista os backups no Google Drive |
| `testar-restauracao [--backup NOME]` | restaura num banco **temporário**, confere e apaga; não toca nos dados |
| `restaurar --backup NOME` | restauração real, com confirmação obrigatória |
| `agendador` | processo contínuo que executa no horário (para contêineres) |

Códigos de saída: 0 sucesso, 1 falha, 2 uso incorreto, 3 já existe uma execução em andamento.

## 3. Configurar o Google Drive e o rclone

> As credenciais OAuth usadas na primeira configuração foram expostas e devem ser consideradas **comprometidas**. Siga os passos abaixo para criar credenciais novas. Nunca envie Client Secret, tokens ou o `rclone.conf` por chat ou e-mail, e nunca os coloque no repositório.

### 3.1 Instalar o rclone
- **Windows:** baixe o ZIP em <https://rclone.org/downloads/>, extraia para `C:\rclone` e confira com `C:\rclone\rclone.exe version`.
- **Linux (Debian/Ubuntu):** `sudo apt install rclone`. Sem root, baixe o binário em <https://rclone.org/downloads/> para uma pasta do seu usuário.
- Confira a instalação:
  ```
  rclone version
  ```

### 3.2 Criar o OAuth Client no Google Cloud (com a conta de backup)
1. Acesse <https://console.cloud.google.com/> entrando com a conta de backup, **não** com a pessoal.
2. **Projeto:** no seletor do topo, clique em *Novo projeto* (por exemplo "backup-loja") e selecione-o.
3. **API:** *APIs e serviços → Biblioteca*, pesquise **Google Drive API** e clique em **Ativar**.
4. **Google Auth Platform:** no menu, *Google Auth Platform → Branding* (tela de consentimento). Preencha o nome do app e o e-mail de suporte; em *Público*, escolha **Externo**.
5. **Usuário de teste:** em *Público → Usuários de teste*, adicione o e-mail da conta de backup. No modo de teste, o Google expira a autorização em cerca de 7 dias. Para não precisar reautenticar toda semana, publique o app (*Público → Publicar app*). Por ser de uso próprio, o Google mostra um aviso de "app não verificado" na hora de autorizar, que pode ser aceito.
6. **Escopo:** em *Acesso a dados*, adicione somente `.../auth/drive.file` (não sensível: o app pode ser publicado sem verificação e o token não expira em 7 dias). O rclone só enxerga os arquivos que ele mesmo criou, nunca o restante do Drive.
   - Depois de publicar, reconecte (`rclone config reconnect google_backup:`) para obter um token que não expira em 7 dias. A publicação pede uma página inicial e uma política de privacidade públicas.
clone config reconnect google_backup:) para obter um token que não expira em 7 dias.
7. **Cliente:** *Clientes → Criar cliente → Tipo: App para computador (Desktop app)* → Criar. Copie o **ID do cliente** e a **Chave secreta** direto para o `rclone config`, sem colá-los em nenhum outro lugar.
8. **Ao trocar de cliente:** em *Clientes*, exclua o OAuth Client antigo. Em <https://myaccount.google.com/permissions> da conta de backup, remova o acesso antigo do rclone.

### 3.3 Criar (ou recriar) o remote `google_backup`
Use um terminal no computador onde o backup vai rodar.

1. Abra o assistente:
   ```
   rclone config
   ```
2. Se `google_backup` já existir, escolha `d` (delete) para apagá-lo. Depois escolha `n` (new remote) e digite o nome `google_backup`.
3. Responda às perguntas assim:
   - **Storage:** `drive` (Google Drive).
   - **client_id** e **client_secret:** cole os valores do item 3.2. Eles ficam só no `rclone.conf` local.
   - **scope:** `drive.file` (somente arquivos criados pelo rclone). Para mudar uma configuração existente: `rclone config update google_backup scope drive.file` e `rclone config reconnect google_backup:`.
   - **service_account_file:** deixe vazio.
   - **Edit advanced config?** `n`.
   - **Use web browser to automatically authenticate?** `y` se houver navegador neste computador. Faça login com a conta de backup e autorize.
4. **Servidor sem navegador:** responda `n` na última pergunta e rode o comando indicado em um computador com navegador. No Windows, por exemplo:
   ```
   rclone authorize "drive" "<client_id>" "<client_secret>"
   ```
   Cole a resposta (o token) de volta no servidor. Esse texto é um segredo: não o salve em arquivos nem em mensagens.
5. **Configure team drive?** `n`. Confirme com `y` e saia com `q`.
6. Para proteger o arquivo com senha: `rclone config` → `s` (set configuration password). Nesse caso a variável `RCLONE_CONFIG_PASS` precisa estar disponível ao processo de backup; a seção 7 explica os prós e contras.

### 3.4 Conferir o acesso e criar as pastas
Rode os comandos um de cada vez:

1. Mostra onde está o arquivo de configuração (protegido; não o compartilhe):
   ```
   rclone config file
   ```
2. Deve listar `google_backup:`:
   ```
   rclone listremotes
   ```
3. Lista as pastas da raiz do Drive; se responder, a autenticação funciona:
   ```
   rclone lsd google_backup:
   ```
4. Mostra o espaço total, usado e livre da conta:
   ```
   rclone about google_backup:
   ```
5. Cria a pasta principal (não faz nada se ela já existir):
   ```
   rclone mkdir google_backup:BACKUPS/Sistema-Loja
   ```
6. Cria as quatro subpastas (a ferramenta também as cria sozinha):
   ```
   rclone mkdir google_backup:BACKUPS/Sistema-Loja/Diarios
   rclone mkdir google_backup:BACKUPS/Sistema-Loja/Semanais
   rclone mkdir google_backup:BACKUPS/Sistema-Loja/Mensais
   rclone mkdir google_backup:BACKUPS/Sistema-Loja/Arquivos
   ```
7. Envia um arquivo de teste:
   ```
   rclone copy arquivo-teste.txt google_backup:BACKUPS/Sistema-Loja
   ```
8. Confirma que o arquivo chegou, com o tamanho:
   ```
   rclone ls google_backup:BACKUPS/Sistema-Loja
   ```
9. Baixa o arquivo de volta para conferir a recuperação:
   ```
   rclone copyto google_backup:BACKUPS/Sistema-Loja/arquivo-teste.txt recuperado.txt
   ```
10. Apaga o arquivo de teste:
   ```
   rclone deletefile google_backup:BACKUPS/Sistema-Loja/arquivo-teste.txt
   ```
11. Por fim, a conferência completa feita pela própria ferramenta:
   ```
   ferramenta-backup verificar
   ```

**Diferenças entre Windows e Linux:** no Windows use `rclone.exe` ou o caminho completo, e as barras nos caminhos de rede do Drive continuam sendo `/`. Nos dois sistemas, use aspas em caminhos com espaço. O arquivo de configuração fica em `%APPDATA%\rclone\rclone.conf` no Windows e em `~/.config/rclone/rclone.conf` no Linux.

## 4. A chave de criptografia

- **Gerar:** feito pelo instalador da loja. Em outro ambiente, use o comando `gerar-chave`. O arquivo tem o formato `LOJA-BACKUP-CHAVE-v1:<base64>`, com 32 bytes aleatórios.
- **Guardar a cópia de segurança, obrigatório:** rode `mostrar-chave` e guarde o texto em **dois lugares fora do computador**, por exemplo um gerenciador de senhas (Bitwarden, 1Password) e uma cópia impressa num local seguro.
  - Nunca guarde a chave no Google Drive dos backups, no repositório, em e-mail ou em chat.
- **Proteger:** o arquivo fica com permissão só do seu usuário (`config\chave-backup.txt` na loja; `chmod 600` ou um volume somente leitura no servidor).
- **Recuperar num servidor novo:** recrie o arquivo com o texto guardado, numa única linha, e aponte `chave.arquivo` para ele.
- **Identificador:** cada backup registra os 8 primeiros bytes do hash da chave. A ferramenta avisa se você usar a chave errada.
- **Perda da chave:** é **irreversível** para os backups existentes. Se perceber que perdeu a chave, mas ainda tiver o sistema funcionando:
  1. Gere uma nova chave em outro arquivo e aponte `chave.arquivo` para ele.
  2. Faça um backup imediato.
  3. Guarde a nova cópia. Os backups antigos ficam ilegíveis.
- **Trocar a chave** (por suspeita de vazamento): faça o mesmo procedimento. Mantenha a chave antiga guardada enquanto existirem backups antigos que dependam dela (até 6 meses, por causa dos mensais).

## 5. Usuário do banco para backup
O backup usa um usuário **somente leitura**. Os comandos `testar-restauracao` e `restaurar` usam um usuário administrador (`banco.admin.*`).

```sql
CREATE USER 'loja_backup'@'%' IDENTIFIED BY '<senha longa>';
GRANT SELECT, SHOW VIEW, TRIGGER, LOCK TABLES, EVENT ON loja_roupas.* TO 'loja_backup'@'%';
GRANT SHOW_ROUTINE ON *.* TO 'loja_backup'@'%';   -- MySQL 8.0.20+, para exportar rotinas
```
A instalação da loja e o `docker-compose.prod.yml` (`infra/mysql-init`) já criam esse usuário. Em bancos gerenciados que não permitem `SHOW_ROUTINE`, use o usuário principal do banco.

## 6. Configuração por ambiente
Todas as opções estão em `infra/backup/backup.properties.exemplo`. Qualquer uma pode vir de uma variável `BACKUP_*`, como `BACKUP_BANCO_SENHA`, ou de arquivo, como `banco.senha.arquivo`.

| Ambiente | Onde fica a configuração | Agendador |
|---|---|---|
| Computador da loja | `C:\LojaRoupas\config\backup.properties` (gerado pelo instalador; pasta restrita ao usuário) | Agendador de Tarefas, 02:00 |
| VPS com Docker | variáveis no `docker-compose.prod.yml` e `.env`; `./segredos/rclone/rclone.conf` e `./segredos/chave/chave-backup.txt` (`chmod 700` na pasta, `600` nos arquivos) | serviço `backup` (`agendador`) |
| VPS sem Docker | arquivo `.properties` fora do repositório (`chmod 600`) | `cron` com `0 2 * * *`, `systemd timer`, ou `scripts/backup.sh agendador` como serviço |
| Hospedagem gerenciada (sem root, sem cron, banco remoto) | rodar a ferramenta **fora** da hospedagem, por exemplo no computador da loja ou numa VPS pequena, apontando `banco.host` para o MySQL gerenciado (com SSL, se exigido) | o agendador do local escolhido |

- **Docker e o `rclone.conf`:** gere o arquivo no próprio servidor com `rclone config --config ./segredos/rclone/rclone.conf`, usando o fluxo sem navegador do item 3.3. **Não copie** o `rclone.conf` do Windows: além de conter o token, a autorização antiga está comprometida. A pasta precisa permitir escrita, porque o rclone renova o token e regrava o arquivo.
- **Fotos em hospedagem gerenciada:** se o provedor não oferecer disco persistente, as fotos se perdem a cada nova publicação. Nesse caso é preciso um volume persistente ou um armazenamento de objetos. Avalie isso ao escolher a hospedagem; nada disso foi implementado ainda.
- **Alertas:** `alerta.url` recebe um POST JSON com `{sistema, evento, mensagem, text, dataHora}`. O campo `text` é compatível com webhooks de Slack, Discord (via `/slack`) e Google Chat. Sem webhook, o aviso aparece no sistema e no registro. Na instalação para Windows também há aviso por e-mail (seção 8.1.1).

## 7. Segurança
- Os backups são cifrados **antes** de sair do computador. O Google só guarda dados ilegíveis.
- A chave nunca é enviada junto com os backups e nunca aparece nos registros. As senhas do banco vão para o `mysqldump` por um arquivo temporário com permissão restrita, que é apagado logo em seguida.
- O rclone recebe somente nomes de arquivo; linhas de erro que pareçam conter credenciais são omitidas dos registros.
- Só quem tem acesso à pasta de configuração (o usuário do Windows da loja, ou o administrador do servidor) consegue executar backups e restaurações manuais.
- **Ponto de atenção:** o `rclone.conf` guarda um token restrito (`drive.file`) aos arquivos de backup: não dá acesso ao restante do Drive nem à conta Google. Quem o obtiver pode **apagar** backups, mas não lê-los, porque estão cifrados. Para cortar o acesso: myaccount.google.com/permissions → remover o app. Proteja a conta do computador ou servidor e ative a verificação em duas etapas na conta Google de backup.

## 8. Restauração

### 8.1 Teste periódico (não destrutivo)
```
ferramenta-backup testar-restauracao
```
O comando baixa o backup mais recente, confere o hash, decifra e valida o manifesto. Em seguida restaura num banco temporário `restauracao_teste_*`, recupera e confere as fotos, valida a consistência (estoque = movimentações, caderneta = dívidas, vendas = recebido + fiado, migrações) e **apaga o banco temporário**.

Faça uma vez por mês e depois de toda mudança de computador ou servidor. Na instalação para Windows, o teste mensal é **automático**: a tarefa "Loja Roupas - Teste mensal" roda todos os dias às 10h (ou ao ligar o computador) e executa o teste quando o do mês ainda não passou. Se falhar, repete no dia seguinte. Manual: `C:\LojaRoupas\scripts\teste-mensal.ps1 -Agora`.

### 8.1.1 Aviso por e-mail (Windows)
`powershell -ExecutionPolicy Bypass -File C:\LojaRoupas\scripts\configurar-email.ps1` (o Windows bloqueia scripts digitados direto no PowerShell) pergunta o e-mail que envia (Gmail), o que recebe e a **senha de app** do Gmail (exige verificação em duas etapas; criada em <https://myaccount.google.com/apppasswords>), e envia um e-mail de teste. A partir daí:
- todo mês chega o resultado do teste de restauração (**OK** ou **FALHOU**, com os detalhes);
- todo dia em que o backup diário falhar chega um aviso.

A senha de app fica cifrada pelo Windows em `config\email.json` (só o usuário do Windows que a configurou, naquele computador, consegue usá-la). Os envios, sem conteúdo, ficam em `logs\avisos-email.log`. Para desligar: `configurar-email.ps1 -Remover`. Para trocar a senha: rode o script de novo.

### 8.2 Recuperação total em infraestrutura nova
1. **Preparar o servidor:** um computador Windows ou Linux com Java 21, cliente e servidor MySQL 8 (ou um MySQL gerenciado) e rclone.
2. **Instalar a aplicação:**
   - Computador da loja: `.\scripts\build.ps1` e `.\scripts\instalar-loja.ps1`. Ele cria um banco vazio, a configuração e uma chave nova, que **não** será usada.
   - Docker: siga a seção 2 de `docs/IMPLANTACAO.md`, **sem** abrir o sistema ao público ainda.
3. **Configurar o rclone** com o remote `google_backup` (seção 3) e conferir com `rclone lsd google_backup:BACKUPS/Sistema-Loja`.
4. **Recuperar a chave:**
   - Computador da loja: substitua o conteúdo de `C:\LojaRoupas\config\chave-backup.txt` pelo texto guardado.
   - Docker: grave-o em `segredos/chave/chave-backup.txt`.
5. **Pare o sistema** antes de restaurar:
   - Loja: `C:\LojaRoupas\scripts\parar.ps1`.
   - Docker: `docker compose -f docker-compose.prod.yml stop app`.
6. **Escolher o backup** e rodar a restauração:
   ```
   ferramenta-backup listar
   ferramenta-backup restaurar --backup loja_AAAAMMDD_HHMMSS.lbk
   ```
   A ferramenta baixa o arquivo e confere o hash, decifra e autentica, valida o manifesto e a exportação, e recupera e confere as fotos.
   - Se o banco de destino tiver tabelas, ela **pede que você digite o nome do banco** e salva antes uma cópia cifrada do estado atual em `antes-de-restaurar/`.
   - Depois recria o banco, importa, copia as fotos para `arquivos.diretorio` e verifica a consistência.
   - Na loja, `C:\LojaRoupas\scripts\restaurar.ps1 -Backup <nome>` faz tudo isso e ainda para e reinicia o sistema.
7. **Variáveis de ambiente:**
   - Loja: o instalador já as configura.
   - Docker: confira o `.env`. As senhas novas do banco não precisam ser as antigas, porque os usuários do MySQL não fazem parte do backup do banco `loja_roupas`.
8. **Iniciar o sistema:**
   - Loja: `iniciar.ps1`.
   - Docker: `docker compose ... start app`.
   - O Flyway confere as migrações; uma versão mais nova do sistema aplica as que faltarem.
9. **Conferir:** entre no sistema, confira as últimas vendas, a caderneta e algumas fotos. Depois rode `executar` para gerar o primeiro backup do novo ambiente.

**O que o backup do banco NÃO inclui:** os usuários e senhas do MySQL e a configuração do sistema. Esses itens são recriados pela instalação. Os logins do sistema (tabela `usuario`) estão no backup: use o mesmo e-mail e senha de antes.

### 8.3 Falha durante uma atualização ("Atualização com falha")
O instalador (`scripts\instalar-loja.ps1`) faz, nesta ordem: para o sistema, guarda o `.jar` atual como `loja-roupas.jar.anterior`, troca a versão e cria uma cópia cifrada local do banco (`backup\copias-locais\*_local.lbk`).

- **A cópia falhou:** a versão anterior é recolocada e nada mais muda.
- **A versão nova não iniciou** (ex.: migração do banco interrompida no meio, que deixa o banco "meio migrado", já que o MySQL não desfaz DDL): **a volta é automática**. O instalador restaura o banco a partir da cópia feita segundos antes, recoloca o `.jar.anterior` e sobe o sistema. Termina com a mensagem "Atualização desfeita…" e o sistema funcionando como antes. Nenhuma venda se perde, porque o sistema estava parado durante a atualização. O estado do banco no momento da falha também fica guardado, cifrado, em `backup\antes-de-restaurar\`, para diagnóstico. Testado em 26/11/2026 com uma migração quebrada de propósito.
- **A volta automática também falhou** (mensagem "NÃO conseguiu restaurar os dados"): não use o sistema. Faça a volta à mão, no PowerShell, sem internet:
```
C:\LojaRoupas\scripts\parar.ps1
C:\LojaRoupas\scripts\ferramenta-backup.ps1 restaurar --backup C:\LojaRoupas\backup\copias-locais\loja_..._local.lbk
copy C:\LojaRoupas\loja-roupas.jar.anterior C:\LojaRoupas\loja-roupas.jar
C:\LojaRoupas\scripts\iniciar.ps1
```
Use a cópia `*_local.lbk` mais recente (a do horário da atualização). A restauração pede para digitar `loja_roupas` como confirmação. As fotos não mudam numa atualização.

### 8.4 Exclusão acidental de dados
1. Restaure o backup do dia anterior num **banco temporário**: crie outra instalação de teste ou use `testar-restauracao`, que apaga o banco temporário ao final. Para examinar os dados, restaure com `restaurar` numa configuração de teste que aponte para outro `banco.nome`.
2. Copie de lá apenas o que foi perdido.
3. Restaurar o backup inteiro no banco real desfaz também tudo o que foi lançado depois dele.

## 9. Diagnóstico
| Sintoma | Verificar |
|---|---|
| Faixa "Backup: …" no sistema | `ferramenta-backup verificar`; o registro em `backup/registros/backup-AAAA-MM.jsonl` mostra a etapa com falha |
| `remote 'google_backup' não existe` | `rclone listremotes`; a tarefa roda com o mesmo usuário do Windows que configurou o rclone? |
| `Sem acesso ao armazenamento externo` | o token expirou (app OAuth em modo de teste: 7 dias) → `rclone config reconnect google_backup:` |
| `Espaço insuficiente` | espaço livre local (`espaco.minimo-livre-local-mb`) ou na conta Google (`rclone about google_backup:`); esvazie a lixeira do Drive |
| `Já existe um backup ou restauração em andamento` | outra execução ativa; se não houver, o arquivo `backup.lock` é liberado automaticamente quando o processo termina |
| `Este backup foi cifrado com outra chave` | use a chave da época do backup (veja o identificador no registro) |
| `arquivo alterado, incompleto ou chave incorreta` | arquivo danificado; use outro backup (semanal ou mensal) |

Arquivos `.parcial` no Drive são envios interrompidos. Eles nunca são usados na restauração e são removidos pelo próximo backup bem-sucedido. Os arquivos apagados pela retenção vão para a lixeira do Drive (30 dias) e continuam ocupando a cota até serem eliminados de lá.
