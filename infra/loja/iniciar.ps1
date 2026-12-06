# Inicia o banco e o sistema (se ja nao estiverem ativos). -Abrir abre o navegador.
param([switch]$Abrir)
. (Join-Path $PSScriptRoot 'comum.ps1')
$cfg = Get-Config
Start-Sistema $cfg
if ($Abrir) { Start-Process "http://localhost:$($cfg.porta)" }
Write-Output "Sistema ativo em http://localhost:$($cfg.porta)"
