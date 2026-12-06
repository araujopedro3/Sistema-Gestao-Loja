# Teste mensal da restauração do backup, com aviso do resultado por e-mail.
# Agendado todos os dias: só executa se o teste do mês ainda não passou. Assim, com o computador desligado
# no dia, o teste roda no próximo dia em que for ligado; e se falhar, é repetido (e avisado) no dia seguinte.
# Uso manual: .\teste-mensal.ps1 -Agora [-Backup <nome ou arquivo .lbk>]
# Arquivo em UTF-8 com BOM: o PowerShell 5.1 precisa do BOM para ler os acentos do e-mail.
param([switch]$Agora, [string]$Backup = 'mais-recente')
. (Join-Path $PSScriptRoot 'comum.ps1')
$cfg = Get-Config
$estado = Join-Path $Raiz 'config\teste-mensal.json'
$mes = Get-Date -Format 'yyyy-MM'
if (-not $Agora -and (Test-Path $estado)) {
  $ultimo = Get-Content $estado -Raw -Encoding UTF8 | ConvertFrom-Json
  if ($ultimo.sucesso -and $ultimo.mes -eq $mes) { exit 0 }
}
Start-Banco $cfg
# Se o backup diário estiver em andamento (computador ligado agora), espera e tenta de novo.
for ($tentativa = 1; $tentativa -le 6; $tentativa++) {
  $r = Invoke-FerramentaBackupComSaida @('testar-restauracao', '--backup', $Backup)
  if ($r.Codigo -eq 0 -or -not ($r.Linhas -match 'em andamento')) { break }
  Start-Sleep -Seconds 600
}
$ok = $r.Codigo -eq 0
$quando = Get-Date -Format 'dd/MM/yyyy HH:mm'
if ($ok) {
  $assunto = 'Teste mensal do backup: OK'
  $texto = @(
    "O teste mensal do backup foi concluído com SUCESSO em $quando.",
    '',
    'O backup mais recente foi baixado do Google Drive, decifrado, restaurado em um banco temporário e conferido',
    '(estoque, caderneta, vendas e fotos). Os dados da loja não foram alterados.',
    'O próximo teste será no mês que vem.')
} else {
  $assunto = 'Teste mensal do backup: FALHOU'
  $texto = @(
    "O teste mensal do backup FALHOU em $quando.",
    '',
    'Os dados da loja não foram alterados, mas pode não ser possível recuperá-los a partir do backup.',
    'O teste será repetido amanhã. Procure o responsável técnico com os detalhes abaixo.')
}
$enviado = Send-AvisoEmail $assunto ((@($texto) + '' + 'Detalhes:' + $r.Linhas) -join "`r`n")
[ordered]@{ mes = $mes; dataHora = (Get-Date -Format s); sucesso = $ok; emailEnviado = $enviado } | ConvertTo-Json | Out-File $estado -Encoding utf8
exit $r.Codigo
