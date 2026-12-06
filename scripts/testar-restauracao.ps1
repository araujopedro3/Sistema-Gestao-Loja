# Restaura o backup mais recente em um banco TEMPORARIO, confere e descarta. Nao altera o banco original.
# Exige um usuario que possa criar bancos (ROOT_USERNAME/ROOT_PASSWORD; padrao: root do MySQL isolado de desenvolvimento).
param([string]$Banco = 'loja_roupas', [string]$Servidor = '127.0.0.1', [int]$Porta = 3307, [string]$Origem, [string]$Arquivo)
$ErrorActionPreference = 'Stop'
$raiz = Split-Path $PSScriptRoot -Parent
$bin = if ($env:MYSQL_BIN) { $env:MYSQL_BIN } else { 'C:\Program Files\MySQL\MySQL Server 8.0\bin' }
if (-not $Origem) { $Origem = Join-Path $raiz 'backups' }
if (-not $Arquivo) { $Arquivo = (Get-ChildItem $Origem -Filter "${Banco}_*.sql.zip" | Sort-Object Name | Select-Object -Last 1).FullName }
if (-not $Arquivo) { throw 'Nenhum backup encontrado.' }
$usuario = if ($env:ROOT_USERNAME) { $env:ROOT_USERNAME } else { 'root' }
if ($env:ROOT_PASSWORD) { $env:MYSQL_PWD = $env:ROOT_PASSWORD }
$temp = "restauracao_teste_$PID"
$pasta = Join-Path ([IO.Path]::GetTempPath()) $temp
function Invoke-Sql([string]$sql, [string]$db) {
  $a = @('--no-defaults', '-h', $Servidor, '-P', $Porta, '-u', $usuario, '-N', '-e', $sql); if ($db) { $a += $db }
  $r = & "$bin\mysql.exe" @a
  if ($LASTEXITCODE -ne 0) { throw "SQL falhou: $sql" }
  $r
}
try {
  Expand-Archive $Arquivo $pasta
  $sqlArq = (Get-ChildItem $pasta -Filter *.sql)[0].FullName.Replace('\', '/')
  Invoke-Sql "CREATE DATABASE $temp CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci"
  Invoke-Sql "source $sqlArq" $temp | Out-Null
  foreach ($t in 'usuario','produto','variacao_produto','movimentacao_estoque','cliente','venda','item_venda','conta_receber','recebimento','lancamento_caderneta','conta_pagar','pagamento_realizado','auditoria') {
    '{0,-25} restaurado={1} atual={2}' -f $t, (Invoke-Sql "SELECT COUNT(*) FROM $temp.$t"), (Invoke-Sql "SELECT COUNT(*) FROM $Banco.$t")
  }
  $div = Invoke-Sql "SELECT COUNT(*) FROM $temp.variacao_produto v WHERE v.estoque_atual <> (SELECT COALESCE(SUM(m.quantidade),0) FROM $temp.movimentacao_estoque m WHERE m.variacao_id = v.id)"
  if ($div -ne '0') { throw "Divergencias de estoque: $div" }
  Write-Output "OK: $Arquivo restaurado e conferido."
} finally {
  Invoke-Sql "DROP DATABASE IF EXISTS $temp"
  if (Test-Path $pasta) { Remove-Item $pasta -Recurse -Force }
  if (Test-Path Env:MYSQL_PWD) { Remove-Item Env:MYSQL_PWD }
}
