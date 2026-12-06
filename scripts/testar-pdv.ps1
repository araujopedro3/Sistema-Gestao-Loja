# Sobe o sistema COMPILADO (como na loja) para testar o PDV, o modo sem conexao e o PWA.
# Usa o banco de desenvolvimento (3307) e liga o botao "dados de exemplo" (somente teste).
# Porta 8081: a 8080 e da instalacao da loja (C:\LojaRoupas) quando ela existe neste computador.
# Uso:
#   1a vez:  $env:ADMIN_EMAIL='voce@teste.com'; $env:ADMIN_SENHA='uma-senha-longa'; .\scripts\testar-pdv.ps1 -Compilar
#   depois:  .\scripts\testar-pdv.ps1            (Ctrl+C encerra)
param([switch]$Compilar)
$ErrorActionPreference = 'Stop'
$raiz = Split-Path $PSScriptRoot -Parent
$porta = 8081

$cliente = New-Object System.Net.Sockets.TcpClient
$ocupada = $false
try { $cliente.Connect('127.0.0.1', $porta); $ocupada = $true } catch { } finally { $cliente.Dispose() }
if ($ocupada) { throw "A porta $porta ja esta em uso (outro teste aberto?). Feche-o antes de iniciar." }

& (Join-Path $PSScriptRoot 'dev-db.ps1')
if (-not $env:JAVA_HOME -or -not (& "$env:JAVA_HOME\bin\javac.exe" -version 2>&1 | Select-String ' 21\.')) {
  $jdk = Get-ChildItem "$env:USERPROFILE\.jdks" -Directory -ErrorAction SilentlyContinue | Where-Object Name -match '21' | Select-Object -First 1
  if ($jdk) { $env:JAVA_HOME = $jdk.FullName } else { throw 'Defina JAVA_HOME apontando para um JDK 21.' }
}
$jar = Join-Path $raiz 'backend\target\loja-roupas.jar'
if ($Compilar -or -not (Test-Path $jar)) { & (Join-Path $PSScriptRoot 'build.ps1') -PularTestes }
# As variaveis valem so durante este teste (nao ficam no PowerShell depois, para nao contaminar outro sistema).
$antes = @{ demo = $env:APP_DEMO_HABILITADO; porta = $env:PORT }
try {
  $env:APP_DEMO_HABILITADO = 'true'
  $env:PORT = "$porta"
  Write-Output "Abra http://localhost:$porta (Chrome ou Edge). Ctrl+C encerra."
  & "$env:JAVA_HOME\bin\java.exe" -jar $jar
} finally {
  $env:APP_DEMO_HABILITADO = $antes.demo
  $env:PORT = $antes.porta
}
