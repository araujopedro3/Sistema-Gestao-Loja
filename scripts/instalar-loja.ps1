# Instala (ou atualiza) o sistema no computador da loja, sem Docker e sem precisar de administrador.
# Requisitos: JDK/JRE 21 e os programas do MySQL 8 (nao usa o servico MySQL da maquina: cria um banco proprio).
# Uso: .\scripts\instalar-loja.ps1            (pergunta e-mail e senha do administrador na primeira vez)
param(
  [string]$Destino = 'C:\LojaRoupas', [int]$Porta = 8080, [int]$PortaBanco = 3308,
  [string]$AdminEmail, [securestring]$AdminSenha, [string]$AdminNome = 'Administrador',
  # Nome nos atalhos, na tela de entrada e no aplicativo. Padrao: o da instalacao existente, ou 'Loja de Roupas'.
  [string]$NomeLoja,
 [string]$JavaHome, [string]$MysqlBin,
  [string]$Rclone, [string]$NomeTarefa = 'Loja Roupas - Backup', [string]$NomeTarefaTeste = 'Loja Roupas - Teste mensal', [string]$PastaInicializar = [Environment]::GetFolderPath('Startup'),
  [string]$PastaAtalho = [Environment]::GetFolderPath('Desktop'), [switch]$SemAgendamento,
  # Versao a instalar (padrao: a gerada por scripts\build.ps1). Permite testar a atualizacao com outro .jar.
  [string]$Jar
)
$ErrorActionPreference = 'Stop'
$raizProjeto = Split-Path $PSScriptRoot -Parent
$jar = if ($Jar) { $Jar } else { Join-Path $raizProjeto 'backend\target\loja-roupas.jar' }
if (-not (Test-Path $jar)) { throw 'Gere o sistema antes: .\scripts\build.ps1' }

function Find-Java {
  $candidatos = @($JavaHome, $env:JAVA_HOME) + (Get-ChildItem "$env:USERPROFILE\.jdks", 'C:\Program Files\Eclipse Adoptium', 'C:\Program Files\Java' -Directory -ErrorAction SilentlyContinue | ForEach-Object FullName)
  foreach ($c in $candidatos) {
    if ($c -and (Test-Path "$c\bin\javaw.exe") -and (Test-Path "$c\release") -and (Select-String -Path "$c\release" -Pattern 'JAVA_VERSION="21' -Quiet)) { return $c }
  }
  throw 'Java 21 nao encontrado. Instale o Temurin 21 (https://adoptium.net) e tente novamente.'
}
function Find-MySql {
  $candidatos = @($MysqlBin, $env:MYSQL_BIN) + (Get-ChildItem 'C:\Program Files\MySQL' -Directory -Filter 'MySQL Server 8*' -ErrorAction SilentlyContinue | ForEach-Object { "$($_.FullName)\bin" })
  foreach ($c in $candidatos) { if ($c -and (Test-Path "$c\mysqld.exe")) { return $c } }
  throw 'MySQL 8 nao encontrado. Instale o MySQL Community Server 8 e tente novamente.'
}
function Find-Rclone {
  if ($Rclone) { return $Rclone }
  $noPath = Get-Command rclone -ErrorAction SilentlyContinue
  if ($noPath) { return $noPath.Source }
  $baixado = Get-ChildItem "$env:USERPROFILE\Downloads", "$env:ProgramFiles\rclone", 'C:\rclone' -Recurse -Filter rclone.exe -ErrorAction SilentlyContinue | Select-Object -First 1
  if ($baixado) { return $baixado.FullName }
  return 'rclone'
}
function New-Senha {
  $b = New-Object byte[] 24
  $g = [Security.Cryptography.RandomNumberGenerator]::Create(); $g.GetBytes($b); $g.Dispose()
  ([BitConverter]::ToString($b)).Replace('-', '').ToLower()
}

$config = Join-Path $Destino 'config\loja.json'
$nova = -not (Test-Path $config)
if ($nova) {
  if (Test-Path (Join-Path $Destino 'banco')) { throw "Existe um banco em $Destino sem configuracao. Nao vou sobrescrever; verifique." }
  $java = Find-Java; $mysql = Find-MySql
  if (-not $AdminEmail) { $AdminEmail = Read-Host 'E-mail do administrador' }
  if (-not $AdminSenha) { $AdminSenha = Read-Host 'Senha do administrador (10 ou mais caracteres)' -AsSecureString }
  $senhaAdmin = (New-Object PSCredential 'x', $AdminSenha).GetNetworkCredential().Password
  if ($senhaAdmin.Length -lt 10) { throw 'A senha deve ter 10 ou mais caracteres.' }
  'config', 'logs', 'fotos', 'backups', 'scripts' | ForEach-Object { New-Item -ItemType Directory -Force (Join-Path $Destino $_) | Out-Null }
  # Configuracao, banco e backups contem segredos e dados pessoais: somente o usuario atual, administradores e o sistema.
  icacls $Destino /inheritance:r /grant:r "$($env:USERDOMAIN)\$($env:USERNAME):(OI)(CI)F" '*S-1-5-18:(OI)(CI)F' '*S-1-5-32-544:(OI)(CI)F' | Out-Null
  if ($LASTEXITCODE -ne 0) { throw 'Nao foi possivel restringir as permissoes da pasta.' }
  $cfg = [ordered]@{ porta = $Porta; portaBanco = $PortaBanco; javaHome = $java; mysqlBin = $mysql; senhaRoot = (New-Senha); senhaApp = (New-Senha); senhaBackup = (New-Senha) }
  $cfg | ConvertTo-Json | Out-File $config -Encoding utf8
}

Copy-Item (Join-Path $raizProjeto 'infra\loja\*.ps1') (Join-Path $Destino 'scripts') -Force
Copy-Item (Join-Path $raizProjeto 'infra\loja\icone.ico') (Join-Path $Destino 'icone.ico') -Force
. (Join-Path $Destino 'scripts\comum.ps1')
$cfg = Get-Config

# Nome da loja. Instalacoes anteriores a esta opcao nao o tinham na configuracao: vale o nome do atalho ja criado.
function Find-NomeAtalho {
  $sh = New-Object -ComObject WScript.Shell
  $alvo = Join-Path $Destino 'scripts\iniciar.ps1'
  foreach ($a in (Get-ChildItem $PastaAtalho -Filter *.lnk -ErrorAction SilentlyContinue)) {
    $l = $sh.CreateShortcut($a.FullName)
    if ($l.Arguments.Contains($alvo) -and $l.Arguments.Contains('-Abrir')) { return $a.BaseName }
  }
}
$nome = if ($NomeLoja) { $NomeLoja } elseif ($cfg.nomeLoja) { $cfg.nomeLoja } elseif (-not $nova) { Find-NomeAtalho }
$nome = if ($nome) { ([string]$nome).Trim() } else { 'Loja de Roupas' }
if ($nome.Length -gt 60 -or $nome.IndexOfAny([IO.Path]::GetInvalidFileNameChars()) -ge 0) { throw 'Nome da loja invalido: use ate 60 caracteres, sem \ / : * ? " < > |' }
if ($cfg.nomeLoja -ne $nome) {
  $cfg | Add-Member -NotePropertyName nomeLoja -NotePropertyValue $nome -Force
  $cfg | ConvertTo-Json | Out-File $config -Encoding utf8
  $cfg = Get-Config
}

# Usuario do banco so para backup (somente leitura), configuracao fora do repositorio e chave de criptografia.
function Initialize-Backup {
  $atual = Get-Content $config -Raw | ConvertFrom-Json
  if (-not $atual.senhaBackup) {
    $atual | Add-Member -NotePropertyName senhaBackup -NotePropertyValue (New-Senha) -Force
    $atual | ConvertTo-Json | Out-File $config -Encoding utf8
  }
  $script:cfg = Get-Config
  Invoke-MySql $cfg "CREATE USER IF NOT EXISTS 'loja_backup'@'localhost' IDENTIFIED BY '$($cfg.senhaBackup)'; ALTER USER 'loja_backup'@'localhost' IDENTIFIED BY '$($cfg.senhaBackup)'; GRANT SELECT, SHOW VIEW, TRIGGER, LOCK TABLES, EVENT ON loja_roupas.* TO 'loja_backup'@'localhost'; GRANT SHOW_ROUTINE ON *.* TO 'loja_backup'@'localhost';" | Out-Null
  $barra = { param($p) ([string]$p).Replace('\', '/') }
  $props = @(
    '# Gerado pelo instalador. Contem senhas: nao copie para o repositorio nem envie por chat.',
    'banco.host=127.0.0.1', "banco.porta=$($cfg.portaBanco)", 'banco.nome=loja_roupas', 'banco.usuario=loja_backup', "banco.senha=$($cfg.senhaBackup)",
    'banco.admin.usuario=root', "banco.admin.senha=$($cfg.senhaRoot)", "mysql.bin=$(& $barra $cfg.mysqlBin)",
    "arquivos.diretorio=$(& $barra (Join-Path $Destino 'fotos'))", "rclone.executavel=$(& $barra (Find-Rclone))",
    'remoto=google_backup', 'remoto.pasta=BACKUPS/Sistema-Loja', "chave.arquivo=$(& $barra (Join-Path $Destino 'config\chave-backup.txt'))",
    "trabalho.diretorio=$(& $barra (Join-Path $Destino 'backup'))", 'agendamento.hora=02:00', 'agendamento.fuso=America/Sao_Paulo',
    'retencao.diarios=7', 'retencao.semanais=4', 'retencao.mensais=6', 'alerta.url=', "alerta.nome=$nome")
  $arquivoProps = Join-Path $Destino 'config\backup.properties'
  if (Test-Path $arquivoProps) {
    # Preserva ajustes feitos a mao (ex.: alerta.url, rclone.executavel); atualiza somente as senhas geradas.
    $linhas = Get-Content $arquivoProps -Encoding UTF8 | Where-Object { $_ -notmatch '^(banco\.(senha|admin\.senha)|alerta\.nome)=' }
    $linhas += "banco.senha=$($cfg.senhaBackup)", "banco.admin.senha=$($cfg.senhaRoot)", "alerta.nome=$nome"
    [IO.File]::WriteAllLines($arquivoProps, $linhas)
  } else { [IO.File]::WriteAllLines($arquivoProps, $props) }
  if (-not (Test-Path (Join-Path $Destino 'config\chave-backup.txt'))) {
    if ((Invoke-FerramentaBackup @('gerar-chave')) -ne 0) { throw 'Nao foi possivel gerar a chave de backup.' }
    $script:chaveNova = $true
  }
}

if ($nova) {
  if (Test-Porta $cfg.portaBanco) { throw "A porta $($cfg.portaBanco) ja esta em uso. Informe -PortaBanco." }
  # A primeira inicializacao ja define a senha do root: o banco nunca aceita conexao sem senha.
  $init = Join-Path $Destino 'config\init.sql'
  [IO.File]::WriteAllText($init, "ALTER USER 'root'@'localhost' IDENTIFIED BY '$($cfg.senhaRoot)';`nCREATE DATABASE loja_roupas CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;`nCREATE USER 'loja_app'@'localhost' IDENTIFIED BY '$($cfg.senhaApp)';`nGRANT ALL PRIVILEGES ON loja_roupas.* TO 'loja_app'@'localhost';`n")
  try {
    & "$($cfg.mysqlBin)\mysqld.exe" --no-defaults --initialize-insecure "--datadir=$(Join-Path $Destino 'banco')" "--init-file=$($init.Replace('\', '/'))" "--log-error=$(Join-Path $Destino 'logs\banco.log')"
    if ($LASTEXITCODE -ne 0) { throw 'Falha ao criar o banco; veja logs\banco.log.' }
  } finally { Remove-Item $init -Force }
  Copy-Item $jar (Join-Path $Destino 'loja-roupas.jar') -Force
  Start-Banco $cfg
  Initialize-Backup
  $env:ADMIN_NOME = $AdminNome; $env:ADMIN_EMAIL = $AdminEmail; $env:ADMIN_SENHA = $senhaAdmin
} else {
  Write-Output 'Instalacao existente: guardando uma copia cifrada antes de atualizar.'
  # O .jar em uso fica bloqueado pelo Windows: para o sistema, guarda a versao anterior e so entao troca.
  Stop-Aplicacao
  $instalado = Join-Path $Destino 'loja-roupas.jar'
  Copy-Item $instalado "$instalado.anterior" -Force
  Copy-Item $jar $instalado -Force
  Start-Banco $cfg
  try {
    Initialize-Backup
    if ((Invoke-FerramentaBackup @('copia-local')) -ne 0) { throw 'A copia de seguranca falhou.' }
    # A copia recem-criada e o ponto de volta se a versao nova nao iniciar.
    $copiaAntes = Get-ChildItem (Join-Path $Destino 'backup\copias-locais') -Filter '*_local.lbk' | Sort-Object LastWriteTime -Descending | Select-Object -First 1
    if (-not $copiaAntes) { throw 'A copia de seguranca nao foi encontrada.' }
  } catch {
    Copy-Item "$instalado.anterior" $instalado -Force
    Start-Sistema $cfg
    throw "Atualizacao interrompida e versao anterior mantida: $($_.Exception.Message)"
  }
}
try {
  Start-Sistema $cfg
} catch {
  if ($nova) { throw }
  # Atualizacao com falha (ex.: migracao do banco interrompida no meio): volta sozinha para a versao anterior
  # com os dados exatamente como estavam antes da atualizacao. Nenhuma venda e perdida: o sistema estava parado.
  $causa = $_.Exception.Message
  Write-Output "A versao nova nao iniciou ($causa). Voltando a versao anterior e aos dados de antes da atualizacao..."
  Stop-Aplicacao
  # Restaura com a ferramenta da versao nova, que criou a copia; o estado atual tambem e guardado (cifrado) antes.
  if ((Invoke-FerramentaBackup @('restaurar', '--backup', $copiaAntes.FullName, '--confirmar', 'loja_roupas')) -ne 0) {
    throw "A atualizacao falhou e a volta automatica NAO conseguiu restaurar os dados. Nao use o sistema; siga docs\BACKUP.md, 'Atualizacao com falha'. Copia: $($copiaAntes.FullName). Causa: $causa"
  }
  Copy-Item "$instalado.anterior" $instalado -Force
  Start-Sistema $cfg
  throw "Atualizacao desfeita: a versao anterior e os dados de antes da atualizacao foram restaurados e o sistema esta funcionando. Causa: $causa (detalhes em logs\sistema.log)."
} finally { 'ADMIN_NOME','ADMIN_EMAIL','ADMIN_SENHA' | ForEach-Object { Remove-Item "Env:$_" -ErrorAction SilentlyContinue } }

if (-not $SemAgendamento) {
  $ps = Join-Path $PSHOME 'powershell.exe'
  $sh = New-Object -ComObject WScript.Shell
  # Atalhos anteriores deste sistema (outro nome ou versao antiga): removidos para nao ficarem duplicados.
  $alvo = Join-Path $Destino 'scripts\iniciar.ps1'
  foreach ($a in (Get-ChildItem $PastaInicializar, $PastaAtalho -Filter *.lnk -ErrorAction SilentlyContinue)) {
    if ($sh.CreateShortcut($a.FullName).Arguments.Contains($alvo)) { Remove-Item $a.FullName -Force }
  }
  foreach ($a in @(@($PastaInicializar, "$nome (iniciar)", ''), @($PastaAtalho, $nome, ' -Abrir'))) {
    $l = $sh.CreateShortcut((Join-Path $a[0] "$($a[1]).lnk"))
    $l.TargetPath = $ps
    $l.Arguments = "-NoProfile -WindowStyle Hidden -ExecutionPolicy Bypass -File `"$(Join-Path $Destino 'scripts\iniciar.ps1')`"$($a[2])"
    $l.WorkingDirectory = $Destino
    $l.IconLocation = "$(Join-Path $Destino 'icone.ico'),0"
    $l.Description = "Sistema $nome"
    $l.Save()
  }
  $acao = New-ScheduledTaskAction -Execute $ps -Argument "-NoProfile -WindowStyle Hidden -ExecutionPolicy Bypass -File `"$(Join-Path $Destino 'scripts\backup.ps1')`""
  # Todos os dias as 02h (horario de Brasilia). Com o computador desligado, roda assim que ele for ligado.
  # Semanais (domingo) e mensais (dia 1) sao decididos pela propria ferramenta, inclusive quando o dia foi perdido.
  $ajustes = New-ScheduledTaskSettingsSet -StartWhenAvailable -AllowStartIfOnBatteries -DontStopIfGoingOnBatteries -MultipleInstances IgnoreNew -ExecutionTimeLimit (New-TimeSpan -Hours 3)
  Register-ScheduledTask -TaskName $NomeTarefa -Action $acao -Trigger (New-ScheduledTaskTrigger -Daily -At '02:00') -Settings $ajustes -Force | Out-Null
  # Teste mensal da restauracao: conferido todos os dias as 10h, executa uma vez por mes (ver teste-mensal.ps1).
  $acaoTeste = New-ScheduledTaskAction -Execute $ps -Argument "-NoProfile -WindowStyle Hidden -ExecutionPolicy Bypass -File `"$(Join-Path $Destino 'scripts\teste-mensal.ps1')`""
  Register-ScheduledTask -TaskName $NomeTarefaTeste -Action $acaoTeste -Trigger (New-ScheduledTaskTrigger -Daily -At '10:00') -Settings $ajustes -Force | Out-Null
}
Write-Output "Pronto: http://localhost:$($cfg.porta)"
if (-not (Test-Path (Join-Path $Destino 'config\email.json'))) {
  Write-Output "Avisos por e-mail (teste mensal do backup e falhas do backup diario): powershell -ExecutionPolicy Bypass -File `"$(Join-Path $Destino 'scripts\configurar-email.ps1')`""
}
if ($script:chaveNova) {
  Write-Output ''
  Write-Output 'IMPORTANTE: foi criada a chave que protege os backups. Guarde uma copia AGORA, fora deste computador:'
  Write-Output "  $(Join-Path $Destino 'scripts\ferramenta-backup.ps1') mostrar-chave"
  Write-Output 'Sem essa chave, nenhum backup pode ser restaurado.'
}
