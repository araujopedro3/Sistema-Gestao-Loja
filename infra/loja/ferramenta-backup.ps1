# Acesso direto a ferramenta de backup. Exemplos:
#   .\ferramenta-backup.ps1 verificar
#   .\ferramenta-backup.ps1 listar
#   .\ferramenta-backup.ps1 mostrar-chave
param([Parameter(ValueFromRemainingArguments)][string[]]$Argumentos)
. (Join-Path $PSScriptRoot 'comum.ps1')
Start-Banco (Get-Config)
exit (Invoke-FerramentaBackup $Argumentos)
