# Configura o aviso por e-mail: resultado do teste mensal do backup e falhas do backup diário.
# Envio pelo Gmail com uma "senha de app" (exige verificação em duas etapas na conta que envia).
# A senha fica cifrada pelo Windows (só este usuário, neste computador, consegue usá-la) em config\email.json.
# Uso: .\configurar-email.ps1            pergunta os e-mails e a senha de app e envia um e-mail de teste
#      .\configurar-email.ps1 -Remover   desliga o aviso por e-mail
# Arquivo em UTF-8 com BOM: o PowerShell 5.1 precisa do BOM para ler os acentos.
param([string]$Remetente, [string]$Destinatario, [switch]$Remover,
  # Somente para testes do próprio sistema (servidor SMTP local, sem senha de app).
  [string]$Servidor = 'smtp.gmail.com', [int]$Porta = 587, [switch]$SemSsl, [securestring]$Senha)
. (Join-Path $PSScriptRoot 'comum.ps1')
if ($Remover) {
  Remove-Item $ArquivoEmail -Force -ErrorAction SilentlyContinue
  Write-Output 'Aviso por e-mail desligado.'
  exit 0
}
$formato = '^[^@\s]+@[^@\s]+\.[^@\s]+$'
if (-not $Remetente) { $Remetente = (Read-Host 'E-mail que ENVIA os avisos (a conta Gmail)').Trim() }
if (-not $Destinatario) { $Destinatario = (Read-Host 'E-mail que RECEBE os avisos').Trim() }
if ($Remetente -notmatch $formato -or $Destinatario -notmatch $formato) { throw 'E-mail inválido.' }
if (-not $Senha) { $Senha = Read-Host 'Senha de app do Gmail (16 letras; não é a senha normal da conta)' -AsSecureString }
# O Google mostra a senha de app em grupos de 4 letras: os espaços são descartados.
$texto = (New-Object PSCredential 'x', $Senha).GetNetworkCredential().Password -replace '\s', ''
if (-not $texto) { throw 'Senha de app não informada.' }
$cifrada = ConvertTo-SecureString $texto -AsPlainText -Force | ConvertFrom-SecureString
$texto = $null
[ordered]@{ servidor = $Servidor; porta = $Porta; ssl = (-not $SemSsl); remetente = $Remetente; destinatario = $Destinatario; senha = $cifrada } |
  ConvertTo-Json | Out-File $ArquivoEmail -Encoding utf8
$corpo = @(
  'Este é um e-mail de teste do sistema da loja.',
  '',
  'A partir de agora você recebe aqui:',
  '- todo mês, o resultado do teste de restauração do backup (OK ou FALHOU);',
  '- todo dia em que o backup diário falhar, um aviso.') -join "`r`n"
if (Send-AvisoEmail 'Aviso por e-mail configurado' $corpo) {
  Write-Output "Pronto: e-mail de teste enviado para $Destinatario. Confira a caixa de entrada (e o spam)."
} else {
  Write-Output 'O e-mail de teste NAO foi enviado. Confira a senha de app e se a verificação em duas etapas está ativa; depois rode este script de novo.'
  exit 1
}
