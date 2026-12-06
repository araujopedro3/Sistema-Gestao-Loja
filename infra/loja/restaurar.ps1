# RESTAURACAO REAL: substitui os dados atuais pelos do backup escolhido (veja os nomes com: .\ferramenta-backup.ps1 listar).
# O sistema e parado, o estado atual e guardado cifrado e a ferramenta pede confirmacao (digitar loja_roupas).
param([Parameter(Mandatory)][string]$Backup)
. (Join-Path $PSScriptRoot 'comum.ps1')
$cfg = Get-Config
Start-Banco $cfg
Stop-Aplicacao
$codigo = Invoke-FerramentaBackup @('restaurar', '--backup', $Backup)
Start-Sistema $cfg
if ($codigo -eq 0) { Write-Output 'Dados restaurados. Confira as ultimas vendas.' } else { Write-Output 'A restauracao NAO foi concluida; os dados anteriores foram mantidos ou salvos.' }
exit $codigo
