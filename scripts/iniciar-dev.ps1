# Ambiente de desenvolvimento: MySQL isolado (3307), backend (8080) e frontend (5173).
# Na primeira execucao informe o administrador:
#   $env:ADMIN_EMAIL='voce@loja.com'; $env:ADMIN_SENHA='uma-senha-longa'; .\scripts\iniciar-dev.ps1
$ErrorActionPreference = 'Stop'
$raiz = Split-Path $PSScriptRoot -Parent
& (Join-Path $PSScriptRoot 'dev-db.ps1')
if (-not $env:JAVA_HOME -or -not (& "$env:JAVA_HOME\bin\javac.exe" -version 2>&1 | Select-String ' 21\.')) {
  $jdk = Get-ChildItem "$env:USERPROFILE\.jdks" -Directory -ErrorAction SilentlyContinue | Where-Object Name -match '21' | Select-Object -First 1
  if ($jdk) { $env:JAVA_HOME = $jdk.FullName } else { throw 'Defina JAVA_HOME apontando para um JDK 21.' }
}
if (-not (Test-Path (Join-Path $raiz 'frontend\node_modules'))) { Push-Location (Join-Path $raiz 'frontend'); npm ci --no-fund --no-audit; Pop-Location }
# Somente desenvolvimento: libera o botao "Carregar dados de exemplo" (Configuracoes > Exportar dados).
$env:APP_DEMO_HABILITADO = 'true'
Start-Process powershell -WorkingDirectory (Join-Path $raiz 'backend') -ArgumentList '-NoExit', '-Command', '.\mvnw.cmd -q spring-boot:run'
Remove-Item Env:APP_DEMO_HABILITADO -ErrorAction SilentlyContinue  # so o processo do backend herda
Start-Process powershell -WorkingDirectory (Join-Path $raiz 'frontend') -ArgumentList '-NoExit', '-Command', 'npm run dev'
Write-Output 'Abra http://localhost:5173 quando o backend terminar de iniciar.'
