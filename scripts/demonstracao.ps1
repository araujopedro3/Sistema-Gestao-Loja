# SISTEMA DE DEMONSTRACAO (somente para apresentar o sistema). Nada aqui e dado real da loja.
# Usa um banco proprio (loja_demonstracao, no MySQL de desenvolvimento 127.0.0.1:3307), a porta 8082 e uma
# copia do .jar em .local\demonstracao. Nao toca na instalacao da loja (C:\LojaRoupas, porta 8080) nem nos backups.
# Uso:
#   .\scripts\demonstracao.ps1              inicia (na 1a vez cria o banco e carrega os dados de demonstracao)
#   .\scripts\demonstracao.ps1 -Recriar     apaga SOMENTE o banco de demonstracao e carrega os dados de novo
#   .\scripts\demonstracao.ps1 -Parar       encerra o sistema de demonstracao
param([switch]$Recriar, [switch]$Parar)
$ErrorActionPreference = 'Stop'
$raiz = Split-Path $PSScriptRoot -Parent
$porta = 8082
$banco = 'loja_demonstracao'
$pasta = Join-Path $raiz '.local\demonstracao'
$email = 'demonstracao@loja.local'
$senha = 'Demonstracao#2026'
$bin = if ($env:MYSQL_BIN) { $env:MYSQL_BIN } else { 'C:\Program Files\MySQL\MySQL Server 8.0\bin' }
$url = "http://localhost:$porta"

function Test-Porta([int]$p) {
  $c = New-Object System.Net.Sockets.TcpClient
  try { $c.Connect('127.0.0.1', $p); return $true } catch { return $false } finally { $c.Dispose() }
}
function Stop-Demonstracao {
  $pidArq = Join-Path $pasta 'sistema.pid'
  if (Test-Path $pidArq) {
    # So encerra se o processo for mesmo o .jar da demonstracao (apos reiniciar o Windows o numero pode ser
    # reaproveitado por outro programa, inclusive pelo sistema da loja na porta 8080).
    $id = [int](Get-Content $pidArq)
    $proc = Get-CimInstance Win32_Process -Filter "ProcessId = $id" -ErrorAction SilentlyContinue
    if ($proc -and $proc.CommandLine -like "*$(Join-Path $pasta 'loja-roupas.jar')*") {
      Stop-Process -Id $id -Force; Wait-Process -Id $id -Timeout 15 -ErrorAction SilentlyContinue
    }
    Remove-Item $pidArq -Force
  }
}

if ($Parar) { Stop-Demonstracao; Write-Output 'Sistema de demonstracao encerrado.'; exit 0 }

New-Item -ItemType Directory -Force $pasta | Out-Null
& (Join-Path $PSScriptRoot 'dev-db.ps1') | Out-Null
$sql = { param($q) $q | & "$bin\mysql.exe" --no-defaults -h 127.0.0.1 -P 3307 -u root -N }

# Os dados sao gerados em relacao ao dia de hoje (vendas de hoje, vencimentos proximos): no primeiro uso de um
# novo dia, o banco de DEMONSTRACAO e recriado. No mesmo dia, o que foi feito na demonstracao e mantido.
$marca = Join-Path $pasta 'dados-carregados.txt'
if ((Test-Path $marca) -and ((Get-Content $marca -Raw).Trim() -ne (Get-Date -Format 'yyyy-MM-dd'))) {
  Write-Output 'Dados de demonstracao de outro dia: recriando com a data de hoje.'
  $Recriar = $true
}
if ($Recriar) {
  Stop-Demonstracao
  & $sql "DROP DATABASE IF EXISTS $banco;"
}
& $sql "CREATE DATABASE IF NOT EXISTS $banco CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci; GRANT ALL PRIVILEGES ON $banco.* TO 'loja_app'@'%';"

if (Test-Porta $porta) {
  Write-Output "O sistema de demonstracao ja esta aberto: $url"
} else {
  if (-not $env:JAVA_HOME -or -not (Select-String -Path "$env:JAVA_HOME\release" -Pattern 'JAVA_VERSION="21' -Quiet -ErrorAction SilentlyContinue)) {
    $jdk = Get-ChildItem "$env:USERPROFILE\.jdks" -Directory -ErrorAction SilentlyContinue | Where-Object Name -match '21' | Select-Object -First 1
    if ($jdk) { $env:JAVA_HOME = $jdk.FullName } else { throw 'Defina JAVA_HOME apontando para um JDK 21.' }
  }
  $jar = Join-Path $pasta 'loja-roupas.jar'
  $novo = Join-Path $raiz 'backend\target\loja-roupas.jar'
  if (-not (Test-Path $jar)) {
    if (-not (Test-Path $novo)) { & (Join-Path $PSScriptRoot 'build.ps1') -PularTestes }
    Copy-Item $novo $jar
  }
  $vars = @{ PORT = "$porta"; DB_URL = "jdbc:mysql://127.0.0.1:3307/${banco}?useSSL=false&allowPublicKeyRetrieval=true"
    DB_USERNAME = 'loja_app'; DB_PASSWORD = 'dev_loja_password'; UPLOADS_DIR = (Join-Path $pasta 'fotos')
    ADMIN_NOME = "Demonstra$([char]0xE7)$([char]0xE3)o"; ADMIN_EMAIL = $email; ADMIN_SENHA = $senha; LOGGING_LEVEL_ROOT = 'WARN'
    LOJA_NOME = "Loja (demonstra$([char]0xE7)$([char]0xE3)o)"
    # Cookie de sessao com nome proprio: o navegador nao separa cookies por porta, e com o mesmo nome entrar
    # na demonstracao derrubaria a sessao do sistema da loja (8080), e vice-versa.
    SERVER_SERVLET_SESSION_COOKIE_NAME = 'LOJA_SESSAO_DEMONSTRACAO' }
  $antes = @{}; foreach ($k in $vars.Keys) { $antes[$k] = [Environment]::GetEnvironmentVariable($k); [Environment]::SetEnvironmentVariable($k, $vars[$k]) }
  try {
    $p = Start-Process -WindowStyle Hidden -PassThru -FilePath "$env:JAVA_HOME\bin\java.exe" -ArgumentList '-jar', "`"$jar`"" `
      -RedirectStandardOutput (Join-Path $pasta 'sistema.log') -RedirectStandardError (Join-Path $pasta 'sistema-erros.log')
  } finally { foreach ($k in $vars.Keys) { [Environment]::SetEnvironmentVariable($k, $antes[$k]) } }
  Set-Content (Join-Path $pasta 'sistema.pid') $p.Id
  $limite = (Get-Date).AddSeconds(120)
  while ($true) {
    try { if ((Invoke-WebRequest "$url/api/saude" -UseBasicParsing -TimeoutSec 3).StatusCode -eq 200) { break } } catch { }
    if ($p.HasExited -or (Get-Date) -gt $limite) { throw "O sistema de demonstracao nao iniciou; veja $pasta\sistema.log" }
    Start-Sleep -Seconds 1
  }
}

if ($Recriar -and (Test-Path $marca)) { Remove-Item $marca }
if (-not (Test-Path $marca)) {
  node (Join-Path $PSScriptRoot 'demonstracao-dados.mjs') $url $email $senha
  if ($LASTEXITCODE -ne 0) { throw 'Falha ao carregar os dados de demonstracao.' }
  Set-Content $marca (Get-Date -Format 'yyyy-MM-dd')
}
Write-Output "Sistema de DEMONSTRACAO: $url  (e-mail: $email  senha: $senha)"
Start-Process $url
