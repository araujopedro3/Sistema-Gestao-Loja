# Baixa o backup (o mais recente, se nao informado), decifra, restaura em banco TEMPORARIO, confere e descarta.
param([string]$Backup = 'mais-recente')
. (Join-Path $PSScriptRoot 'comum.ps1')
Start-Banco (Get-Config)
exit (Invoke-FerramentaBackup @('testar-restauracao', '--backup', $Backup))
