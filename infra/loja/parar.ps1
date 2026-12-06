# Encerra o sistema e o banco com seguranca.
. (Join-Path $PSScriptRoot 'comum.ps1')
$cfg = Get-Config
Stop-Aplicacao
Stop-Banco $cfg
Write-Output 'Sistema e banco encerrados.'
