# Funcoes compartilhadas pelos scripts instalados no computador da loja.
$ErrorActionPreference = 'Stop'
$script:Raiz = Split-Path $PSScriptRoot -Parent
$script:ArquivoConfig = Join-Path $Raiz 'config\loja.json'

function Get-Config {
  if (-not (Test-Path $ArquivoConfig)) { throw "Instalacao nao encontrada em $Raiz." }
  Get-Content $ArquivoConfig -Raw | ConvertFrom-Json
}

function Test-Porta([int]$porta) {
  $c = New-Object System.Net.Sockets.TcpClient
  try { $c.Connect('127.0.0.1', $porta); return $true } catch { return $false } finally { $c.Dispose() }
}

function Wait-Condicao([scriptblock]$condicao, [int]$segundos, [string]$erro) {
  $limite = (Get-Date).AddSeconds($segundos)
  while (-not (& $condicao)) { if ((Get-Date) -gt $limite) { throw $erro }; Start-Sleep -Milliseconds 500 }
}

# Senha por arquivo de opcoes protegido: nao aparece na lista de processos.
function New-ArquivoOpcoes($cfg, [string]$usuario, [string]$senha) {
  $arq = Join-Path $Raiz ("config\{0}.cnf" -f [guid]::NewGuid().ToString('N'))
  [IO.File]::WriteAllText($arq, "[client]`nhost=127.0.0.1`nport=$($cfg.portaBanco)`nuser=$usuario`npassword=`"$senha`"`n")
  $arq
}

function Invoke-MySql($cfg, [string]$sql, [string]$banco) {
  $opc = New-ArquivoOpcoes $cfg 'root' $cfg.senhaRoot
  try {
    $a = @("--defaults-file=$opc", '--default-character-set=utf8mb4', '-N', '-e', $sql); if ($banco) { $a += $banco }
    $r = & "$($cfg.mysqlBin)\mysql.exe" @a
    if ($LASTEXITCODE -ne 0) { throw 'Comando no banco falhou.' }
    $r
  } finally { Remove-Item $opc -Force }
}

function Start-Banco($cfg) {
  if (Test-Porta $cfg.portaBanco) { return }
  $dados = Join-Path $Raiz 'banco'
  Start-Process -WindowStyle Hidden -FilePath "$($cfg.mysqlBin)\mysqld.exe" -ArgumentList @(
    '--no-defaults', "--datadir=`"$dados`"", "--port=$($cfg.portaBanco)", '--bind-address=127.0.0.1', '--mysqlx=OFF',
    '--character-set-server=utf8mb4', "--log-error=`"$(Join-Path $Raiz 'logs\banco.log')`"")
  Wait-Condicao { Test-Porta $cfg.portaBanco } 90 'O banco nao iniciou; veja logs\banco.log.'
}

function Test-Sistema($cfg) {
  try { (Invoke-WebRequest "http://127.0.0.1:$($cfg.porta)/api/saude" -UseBasicParsing -TimeoutSec 3).StatusCode -eq 200 } catch { $false }
}

function Start-Sistema($cfg) {
  Start-Banco $cfg
  if (Test-Sistema $cfg) { return }
  if (Test-Porta $cfg.porta) { throw "A porta $($cfg.porta) esta em uso por outro programa." }
  $env:SPRING_PROFILES_ACTIVE = 'loja'
  $env:PORT = [string]$cfg.porta
  $env:LOJA_DB_URL = "jdbc:mysql://127.0.0.1:$($cfg.portaBanco)/loja_roupas?useSSL=false&allowPublicKeyRetrieval=true"
  $env:LOJA_DB_USUARIO = 'loja_app'
  $env:LOJA_DB_SENHA = $cfg.senhaApp
  if ($cfg.nomeLoja) { $env:LOJA_NOME = $cfg.nomeLoja }
  $env:LOJA_FOTOS = Join-Path $Raiz 'fotos'
  $env:LOJA_LOG = Join-Path $Raiz 'logs\sistema.log'
  $env:LOJA_BACKUP_ESTADO = Join-Path $Raiz 'backup\registros\estado.json'
  try {
    $p = Start-Process -WindowStyle Hidden -PassThru -FilePath (Join-Path $cfg.javaHome 'bin\javaw.exe') -WorkingDirectory $Raiz -ArgumentList @(
      '-Xmx512m', '-Djava.awt.headless=true', '-jar', "`"$(Join-Path $Raiz 'loja-roupas.jar')`"")
  } finally {
    'SPRING_PROFILES_ACTIVE','PORT','LOJA_DB_URL','LOJA_DB_USUARIO','LOJA_DB_SENHA','LOJA_NOME','LOJA_FOTOS','LOJA_LOG','LOJA_BACKUP_ESTADO' | ForEach-Object { Remove-Item "Env:$_" -ErrorAction SilentlyContinue }
  }
  Set-Content (Join-Path $Raiz 'config\sistema.pid') $p.Id
  Wait-Condicao { (Test-Sistema $cfg) -or $p.HasExited } 120 'O sistema nao iniciou; veja logs\sistema.log.'
  if ($p.HasExited) { throw 'O sistema encerrou ao iniciar; veja logs\sistema.log.' }
}

# Ferramenta de backup (Java, dentro do mesmo .jar). Devolve o codigo de saida.
function Invoke-FerramentaBackup([string[]]$argumentos) {
  $cfg = Get-Config
  $java = Join-Path $cfg.javaHome 'bin\java.exe'
  # A saida vai para a tela (Write-Host); a funcao devolve somente o codigo de saida.
  $ErrorActionPreference = 'Continue'
  & $java '-Dstdout.encoding=UTF-8' '-Dstderr.encoding=UTF-8' "-Dloader.main=br.com.lojaderoupas.backup.FerramentaBackup" -cp (Join-Path $Raiz 'loja-roupas.jar') org.springframework.boot.loader.launch.PropertiesLauncher @argumentos --config (Join-Path $Raiz 'config\backup.properties') 2>&1 |
    ForEach-Object { Write-Host $_ }
  return $LASTEXITCODE
}

function Stop-Aplicacao {
  $arq = Join-Path $Raiz 'config\sistema.pid'
  if (-not (Test-Path $arq)) { return }
  $p = Get-Process -Id ([int](Get-Content $arq)) -ErrorAction SilentlyContinue
  # Confere o programa: o Windows pode ter reutilizado o numero do processo.
  if ($p -and $p.ProcessName -eq 'javaw') { Stop-Process -Id $p.Id -Confirm:$false; $p.WaitForExit(15000) | Out-Null }
  Remove-Item $arq
}

function Stop-Banco($cfg) {
  if (-not (Test-Porta $cfg.portaBanco)) { return }
  $opc = New-ArquivoOpcoes $cfg 'root' $cfg.senhaRoot
  try { & "$($cfg.mysqlBin)\mysqladmin.exe" "--defaults-file=$opc" shutdown } finally { Remove-Item $opc -Force }
  Wait-Condicao { -not (Test-Porta $cfg.portaBanco) } 60 'O banco nao encerrou.'
}
