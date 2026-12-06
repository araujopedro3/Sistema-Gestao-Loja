# Instalador completo para um computador novo: leva Java 21, MySQL 8 e rclone junto e chama scripts\instalar-loja.ps1.
# Uso normal: clique duas vezes em INSTALAR.bat. Os parametros abaixo existem para testes.
param(
  [string]$Destino = 'C:\LojaRoupas', [int]$Porta = 8080, [int]$PortaBanco = 3308,
  [string]$AdminEmail, [securestring]$AdminSenha, [ValidateSet('', 'S', 'N')][string]$Oficial = '', [string]$NomeLoja,
  [string]$PastaAtalho, [string]$PastaInicializar, [switch]$SemAgendamento
)
$ErrorActionPreference = 'Stop'
$aqui = $PSScriptRoot

Write-Output '=== Instalacao do sistema da loja ==='
if (Test-Path (Join-Path $Destino 'config\loja.json')) {
  throw "O sistema ja esta instalado em $Destino. Para atualizar, use scripts\instalar-loja.ps1."
}
# Nome da loja: parametro, arquivo nome-loja.txt gravado por scripts\montar-instalador.ps1 ou pergunta.
$arqNome = Join-Path $aqui 'nome-loja.txt'
if (-not $NomeLoja -and (Test-Path $arqNome)) { $NomeLoja = (Get-Content $arqNome -Encoding UTF8 -Raw).Trim() }
if (-not $NomeLoja) {
  $NomeLoja = (Read-Host 'Nome da loja (Enter = Loja de Roupas)').Trim()
  if (-not $NomeLoja) { $NomeLoja = 'Loja de Roupas' }
}
if (-not $Oficial) {
  do { $Oficial = (Read-Host 'Este computador sera o computador OFICIAL da loja? (S/N)').Trim().ToUpper() } until ($Oficial -in 'S', 'N')
}

# 1. Ferramentas (Java, MySQL e rclone) dentro da pasta do sistema.
$ferramentas = Join-Path $Destino 'ferramentas'
Write-Output 'Copiando Java, MySQL e rclone (pode levar alguns minutos)...'
New-Item -ItemType Directory -Force $ferramentas | Out-Null
Copy-Item (Join-Path $aqui 'ferramentas\*') $ferramentas -Recurse -Force
Get-ChildItem $ferramentas -Recurse -File | Unblock-File
Get-ChildItem $aqui -Recurse -File -Include *.ps1, *.jar | Unblock-File

# 2. Acesso ao Google Drive, se o arquivo rclone.conf foi colocado ao lado deste instalador.
$confOrigem = Join-Path $aqui 'rclone.conf'
$confDestino = Join-Path $env:APPDATA 'rclone\rclone.conf'
$driveCopiado = $false
if (Test-Path $confOrigem) {
  New-Item -ItemType Directory -Force (Split-Path $confDestino) | Out-Null
  if ((Test-Path $confDestino) -and ((Get-FileHash $confDestino).Hash -ne (Get-FileHash $confOrigem).Hash)) {
    Copy-Item $confDestino "$confDestino.anterior" -Force
  }
  Copy-Item $confOrigem $confDestino -Force
  $driveCopiado = $true
  Write-Output 'Acesso ao Google Drive copiado.'
}

# 3. Instalacao do sistema.
$args2 = @{ Destino = $Destino; Porta = $Porta; PortaBanco = $PortaBanco
  NomeLoja = $NomeLoja; JavaHome = (Join-Path $ferramentas 'java'); MysqlBin = (Join-Path $ferramentas 'mysql\bin'); Rclone = (Join-Path $ferramentas 'rclone.exe') }
if ($AdminEmail) { $args2.AdminEmail = $AdminEmail }
if ($AdminSenha) { $args2.AdminSenha = $AdminSenha }
if ($PastaAtalho) { $args2.PastaAtalho = $PastaAtalho }
if ($PastaInicializar) { $args2.PastaInicializar = $PastaInicializar }
if ($SemAgendamento) { $args2.SemAgendamento = $true }
& (Join-Path $aqui 'scripts\instalar-loja.ps1') @args2

# 4. Computador de teste: backups numa pasta separada do Drive, para nao misturar com os do computador oficial.
$props = Join-Path $Destino 'config\backup.properties'
if ($Oficial -eq 'N') {
  $linhas = Get-Content $props | ForEach-Object { if ($_ -match '^remoto\.pasta=') { 'remoto.pasta=BACKUPS/Sistema-Loja-Teste' } else { $_ } }
  [IO.File]::WriteAllLines($props, $linhas)
  Write-Output 'Computador de TESTE: os backups vao para BACKUPS/Sistema-Loja-Teste no Drive.'
}

# 5. Confere o Google Drive.
if (Test-Path $confDestino) {
  Write-Output ''
  Write-Output 'Conferindo o acesso ao Google Drive...'
  & (Join-Path $Destino 'scripts\ferramenta-backup.ps1') verificar
  if ($LASTEXITCODE -eq 0) {
    Write-Output 'Google Drive conectado.'
    if ($driveCopiado) { Remove-Item $confOrigem -Force; Write-Output 'O arquivo rclone.conf foi apagado da pasta do instalador (por seguranca).' }
  } else {
    Write-Output 'ATENCAO: o Google Drive nao respondeu. O sistema funciona, mas o backup nao. Veja o LEIA-ME.txt.'
  }
} else {
  Write-Output ''
  Write-Output 'ATENCAO: o Google Drive nao foi conectado (rclone.conf nao encontrado). O sistema funciona, mas o backup nao. Veja o LEIA-ME.txt.'
}
