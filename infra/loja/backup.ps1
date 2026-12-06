# Backup completo e cifrado para o Google Drive (via rclone), com confirmação. Agendado diariamente às 02h.
# Se falhar, avisa por e-mail (quando configurado em scripts\configurar-email.ps1).
# Arquivo em UTF-8 com BOM: o PowerShell 5.1 precisa do BOM para ler os acentos do e-mail.
. (Join-Path $PSScriptRoot 'comum.ps1')
Start-Banco (Get-Config)
$r = Invoke-FerramentaBackupComSaida @('executar')
if ($r.Codigo -ne 0) {
  $corpo = @(
    "O backup diário do sistema FALHOU em $(Get-Date -Format 'dd/MM/yyyy HH:mm').",
    '',
    'Os dados da loja continuam no computador, mas a cópia de hoje não foi enviada ao Google Drive.',
    'A próxima tentativa é automática, amanhã. Se o aviso se repetir, procure o responsável técnico.',
    '',
    'Detalhes:') + $r.Linhas
  Send-AvisoEmail 'Backup diário FALHOU' ($corpo -join "`r`n") | Out-Null
}
exit $r.Codigo
