# Backup completo e cifrado para o Google Drive (via rclone), com confirmacao. Agendado diariamente as 02h.
. (Join-Path $PSScriptRoot 'comum.ps1')
Start-Banco (Get-Config)
$codigo = Invoke-FerramentaBackup @('executar')
exit $codigo
