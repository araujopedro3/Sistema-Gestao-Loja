# Gera o artefato unico backend\target\loja-roupas.jar com o frontend embutido.
# Uso: .\scripts\build.ps1 [-PularTestes]
param([switch]$PularTestes)
$ErrorActionPreference = 'Stop'
$raiz = Split-Path $PSScriptRoot -Parent
$estatico = Join-Path $raiz 'backend\src\main\resources\static'
function Invoke-Passo([string]$nome, [scriptblock]$acao) { Write-Output "== $nome"; & $acao; if ($LASTEXITCODE -ne 0) { throw "Falhou: $nome" } }
if (-not $env:JAVA_HOME -or -not (& "$env:JAVA_HOME\bin\javac.exe" -version 2>&1 | Select-String ' 21\.')) {
  $jdk = Get-ChildItem "$env:USERPROFILE\.jdks" -Directory -ErrorAction SilentlyContinue | Where-Object Name -match '21' | Select-Object -First 1
  if ($jdk) { $env:JAVA_HOME = $jdk.FullName } else { throw 'Defina JAVA_HOME apontando para um JDK 21.' }
}
Push-Location (Join-Path $raiz 'frontend')
try {
  Invoke-Passo 'npm ci' { npm ci --no-fund --no-audit }
  if (-not $PularTestes) { Invoke-Passo 'testes do frontend' { npm test } }
  Invoke-Passo 'build do frontend' { npm run build }
} finally { Pop-Location }
if (Test-Path $estatico) { Remove-Item $estatico -Recurse -Force }
Copy-Item (Join-Path $raiz 'frontend\dist') $estatico -Recurse
Push-Location (Join-Path $raiz 'backend')
try {
  $extra = if ($PularTestes) { '-DskipTests' } else { '-DskipTests=false' }
  Invoke-Passo 'build do backend' { .\mvnw.cmd -q -B package $extra }
} finally { Pop-Location }
Write-Output "Pronto: backend\target\loja-roupas.jar"
