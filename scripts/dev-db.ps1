# Inicia um MySQL 8 ISOLADO do projeto (127.0.0.1:3307), sem Docker e sem tocar no
# servico MySQL da maquina. Dados em .local\mysql\data (ignorado pelo Git).
# Uso:  .\scripts\dev-db.ps1            inicia (inicializa na primeira vez)
#       .\scripts\dev-db.ps1 -Parar     encerra
param([switch]$Parar)
$ErrorActionPreference = 'Stop'
$raiz = Split-Path $PSScriptRoot -Parent
$bin = if ($env:MYSQL_BIN) { $env:MYSQL_BIN } else { 'C:\Program Files\MySQL\MySQL Server 8.0\bin' }
$base = Join-Path $raiz '.local\mysql'
$dados = Join-Path $base 'data'
$porta = 3307

function Test-Porta {
  $c = New-Object System.Net.Sockets.TcpClient
  try { $c.Connect('127.0.0.1', $porta); return $true } catch { return $false } finally { $c.Dispose() }
}

if (-not (Test-Path "$bin\mysqld.exe")) { throw "mysqld.exe nao encontrado em '$bin'. Defina MYSQL_BIN ou use: docker compose up -d" }

if ($Parar) {
  if (Test-Porta) { & "$bin\mysqladmin.exe" --no-defaults -h 127.0.0.1 -P $porta -u root shutdown }
  Write-Output 'MySQL do projeto encerrado.'; exit 0
}

if (Test-Porta) { Write-Output "Porta $porta ja esta ativa."; exit 0 }
New-Item -ItemType Directory -Force $base | Out-Null
if (-not (Test-Path $dados)) {
  & "$bin\mysqld.exe" --no-defaults --initialize-insecure --console "--datadir=$dados"
}
# O root sem senha so e alcancavel por 127.0.0.1; instancia exclusiva de desenvolvimento.
Start-Process -WindowStyle Hidden -FilePath "$bin\mysqld.exe" -ArgumentList @(
  '--no-defaults', "--datadir=`"$dados`"", "--port=$porta", '--bind-address=127.0.0.1', '--mysqlx=OFF',
  '--innodb-flush-log-at-trx-commit=2', '--character-set-server=utf8mb4', "--log-error=`"$base\mysqld.err`"")
$limite = (Get-Date).AddSeconds(60)
while (-not (Test-Porta)) { if ((Get-Date) -gt $limite) { throw "MySQL nao iniciou; veja $base\mysqld.err" }; Start-Sleep -Milliseconds 500 }
Get-Content (Join-Path $raiz 'database\dev-init\01-bancos-e-usuario.sql') -Raw | & "$bin\mysql.exe" --no-defaults -h 127.0.0.1 -P $porta -u root
Write-Output "MySQL do projeto ativo em 127.0.0.1:$porta."
