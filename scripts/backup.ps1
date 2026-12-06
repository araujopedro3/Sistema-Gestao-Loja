# Backup local (Windows, sem Docker): dump do banco + fotos, com verificacao e retencao.
# Credenciais por variavel de ambiente: DB_USERNAME, DB_PASSWORD (padrao: desenvolvimento).
# Para agendar diariamente: ver docs/IMPLANTACAO.md.
param([string]$Banco = 'loja_roupas', [string]$Servidor = '127.0.0.1', [int]$Porta = 3307, [string]$Destino, [string]$Uploads, [int]$RetencaoDias = 30)
$ErrorActionPreference = 'Stop'
$raiz = Split-Path $PSScriptRoot -Parent
$bin = if ($env:MYSQL_BIN) { $env:MYSQL_BIN } else { 'C:\Program Files\MySQL\MySQL Server 8.0\bin' }
if (-not $Destino) { $Destino = Join-Path $raiz 'backups' }
if (-not $Uploads) { $Uploads = Join-Path $raiz 'backend\uploads' }
New-Item -ItemType Directory -Force $Destino | Out-Null
$usuario = if ($env:DB_USERNAME) { $env:DB_USERNAME } else { 'loja_app' }
$env:MYSQL_PWD = if ($env:DB_PASSWORD) { $env:DB_PASSWORD } else { 'dev_loja_password' }
$arquivo = Join-Path $Destino ("{0}_{1}.sql" -f $Banco, (Get-Date -Format 'yyyyMMdd_HHmmss'))
try {
  & "$bin\mysqldump.exe" --no-defaults -h $Servidor -P $Porta -u $usuario --single-transaction --routines --triggers --no-tablespaces --set-gtid-purged=OFF "--result-file=$arquivo.parcial" $Banco
  if ($LASTEXITCODE -ne 0) { throw 'mysqldump falhou.' }
} finally { Remove-Item Env:MYSQL_PWD }
if ((Get-Content "$arquivo.parcial" -Tail 1) -notmatch 'Dump completed') { throw 'Dump incompleto.' }
Move-Item "$arquivo.parcial" $arquivo
Compress-Archive $arquivo "$arquivo.zip"
Remove-Item $arquivo
if (Test-Path $Uploads) { Copy-Item (Join-Path $Uploads '*') (New-Item -ItemType Directory -Force (Join-Path $Destino 'uploads')).FullName -Force }
Get-ChildItem $Destino -Filter "${Banco}_*.sql.zip" | Where-Object { $_.FullName -ne "$arquivo.zip" -and $_.LastWriteTime -lt (Get-Date).AddDays(-$RetencaoDias) } | Remove-Item
Write-Output "Backup concluido: $arquivo.zip"
