# Implantação

## A. Computador da loja (opção escolhida)
**Requisitos:** Windows, Java 21 (Temurin) e os programas do MySQL Server 8. Não usa Docker nem o serviço MySQL da máquina.

1. `.\scripts\build.ps1` (testes e geração do sistema).
2. Configure o rclone com o remote `google_backup` (passo a passo em [BACKUP.md](BACKUP.md), seção 3).
3. `.\scripts\instalar-loja.ps1 -NomeLoja "Nome da sua loja"`: pergunta e-mail e senha do administrador, cria a chave de backup e agenda o backup diário das 02:00.
4. **Guarde a chave:** `C:\LojaRoupas\scripts\ferramenta-backup.ps1 mostrar-chave` → gerenciador de senhas + cópia impressa.
5. Abra o atalho com o nome da loja na área de trabalho (<http://localhost:8080>).
6. `C:\LojaRoupas\scripts\ferramenta-backup.ps1 executar` e depois `testar-restauracao.ps1`, antes de lançar dados reais. Depois disso, o teste de restauração roda sozinho uma vez por mês.
7. Avisos por e-mail (resultado do teste mensal e falhas do backup diário): `powershell -ExecutionPolicy Bypass -File C:\LojaRoupas\scripts\configurar-email.ps1` ([BACKUP.md](BACKUP.md) §8.1.1).

O sistema inicia com o Windows (após entrar na conta). Backup: cifrado, para o Google Drive, todos os dias às 02:00 (ou ao ligar o PC), com 7 diários, 4 semanais e 6 mensais. Detalhes e recuperação: [BACKUP.md](BACKUP.md).

| Ação | Comando |
|---|---|
| Iniciar / parar | `C:\LojaRoupas\scripts\iniciar.ps1` / `parar.ps1` |
| Backup agora / diagnóstico | `C:\LojaRoupas\scripts\ferramenta-backup.ps1 executar` / `verificar` |
| Teste de restauração agora | `C:\LojaRoupas\scripts\teste-mensal.ps1 -Agora` (envia o resultado por e-mail, se configurado) |
| Aviso por e-mail | `C:\LojaRoupas\scripts\configurar-email.ps1` (configura e envia um teste) / `-Remover` |
| Restaurar | `C:\LojaRoupas\scripts\restaurar.ps1 -Backup <nome>` (pede confirmação e salva o estado atual antes) |
| Atualizar | `.\scripts\build.ps1` e `.\scripts\instalar-loja.ps1` (cópia local cifrada antes; mantém a versão anterior se falhar) |

- O sistema só responde neste computador. Para o celular ou outra máquina, use a opção B (HTTPS).
- **Não apague `C:\LojaRoupas`:** contém o banco, as fotos e as senhas geradas (`config\loja.json`).
- Proteja a conta do Windows com senha: a pasta `config` guarda a chave e o acesso ao Drive de backups.
- Se os scripts forem bloqueados: `powershell -ExecutionPolicy Bypass -File <script>`.

### A.1 Outro computador, sem instalar nada antes
1. Aqui: `.\scripts\build.ps1` e `.\scripts\montar-instalador.ps1 -NomeLoja 'Nome da sua loja'` (sem o nome, o instalador pergunta); compacte `.local\pacote\instalador-loja` (≈235 MB em .zip).
2. Leve **separado** o `%APPDATA%\rclone\rclone.conf` (acesso ao Drive; segredo).
3. No outro PC: extraia o .zip, coloque o `rclone.conf` ao lado do `INSTALAR.bat` e clique duas vezes nele. Ele pergunta se o computador é o oficial (teste → backups em `BACKUPS/Sistema-Loja-Teste`), o e-mail e a senha; confere o Drive e apaga o `rclone.conf` da pasta.
4. Só um computador oficial por vez: ao trocar, desligue o backup e a inicialização do antigo.

Validado em 26/11/2026 em um computador de desenvolvimento, em pasta e portas separadas (Java e MySQL do pacote, login, cópia local cifrada). Não validado: Windows limpo e a etapa do Drive pelo instalador.

## B. Servidor com Docker e HTTPS (opcional, não executado)
> As imagens Docker e o Caddy **ainda não foram executados**; valide antes de usar dados reais.

### 1. Antes de publicar
`.\scripts\build.ps1` (todos os testes) e `npm run e2e` devem passar.

### 2. Servidor Linux com Docker
1. Aponte o domínio para o servidor; libere apenas as portas 80 e 443.
2. `cp .env.example .env`, preencha com senhas longas e únicas e execute `chmod 600 .env`.
3. `docker compose -f docker-compose.prod.yml up -d --build`
4. Entre com `ADMIN_EMAIL`/`ADMIN_SENHA`, troque a senha em Configurações e **apague `ADMIN_SENHA` do `.env`**.
5. Confira: `https://DOMINIO/api/saude` responde `{"status":"ok"}` e `http://` redireciona para `https://`.

O Caddy obtém e renova o certificado. O banco e a aplicação não têm portas públicas.

### 3. Backups (versão anterior, substituída)
O serviço `backup` usa a ferramenta descrita em [BACKUP.md](BACKUP.md): cifra, envia ao Google Drive com rclone, confirma e aplica a retenção 7/4/6. Antes de subir: crie `segredos/rclone/rclone.conf` e `segredos/chave/chave-backup.txt` (BACKUP.md, seções 3, 4 e 6).

- Teste de restauração: `docker compose -f docker-compose.prod.yml run --rm backup testar-restauracao`.
- Restauração e recuperação total: [BACKUP.md](BACKUP.md), seção 8.

### 4. Atualização
Faça um backup, atualize o código e repita `docker compose -f docker-compose.prod.yml up -d --build`.

## Migrações
O Flyway aplica as novas migrações ao iniciar. Nunca edite uma migração já aplicada; crie a próxima (`V3__…`). Para voltar atrás, restaure o backup junto com a versão anterior do sistema.

## Conferência após instalar
Login e logout · produto com grade · venda · venda fiado · Recebi/Não recebi · cancelamento · painel · teste de restauração · reiniciar o Windows e abrir o atalho · relógio correto.
