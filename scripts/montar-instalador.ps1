# Monta o instalador completo (Java 21, MySQL 8 e rclone embutidos) em .local\pacote\instalador-loja.
# Requer: .\scripts\build.ps1 antes; JDK 21 em ~\.jdks, MySQL Server 8.0 em Program Files e rclone em Downloads (ajuste abaixo).
# -NomeLoja: grava o nome no pacote, para o instalador nao precisar perguntar.
param([string]$NomeLoja)
$ErrorActionPreference = 'Stop'
$proj = Split-Path $PSScriptRoot -Parent
$sp = Join-Path $proj '.local'
$pkg = Join-Path $sp 'pacote\instalador-loja'
if (Test-Path (Join-Path $sp 'pacote')) { Remove-Item (Join-Path $sp 'pacote') -Recurse -Force }
New-Item -ItemType Directory -Force $pkg, "$pkg\scripts", "$pkg\infra\loja", "$pkg\backend\target", "$pkg\ferramentas" | Out-Null

Copy-Item "$proj\scripts\instalar-loja.ps1" "$pkg\scripts\"
Copy-Item "$proj\infra\loja\*.ps1", "$proj\infra\loja\icone.ico" "$pkg\infra\loja\"
Copy-Item "$proj\backend\target\loja-roupas.jar" "$pkg\backend\target\"
Copy-Item "$proj\instalador\INSTALAR.ps1", "$proj\instalador\INSTALAR.bat", "$proj\instalador\LEIA-ME.txt" $pkg
if ($NomeLoja) { [IO.File]::WriteAllText((Join-Path $pkg 'nome-loja.txt'), $NomeLoja.Trim(), (New-Object Text.UTF8Encoding $false)) }

# Java 21 (sem jmods, desnecessarios para executar)
$jdk = "$env:USERPROFILE\.jdks\ms-21.0.12.1"
New-Item -ItemType Directory "$pkg\ferramentas\java" | Out-Null
Get-ChildItem $jdk | Where-Object Name -ne 'jmods' | Copy-Item -Destination "$pkg\ferramentas\java" -Recurse

# MySQL 8 portatil: servidor e clientes usados, bibliotecas, mensagens e plugins
$my = 'C:\Program Files\MySQL\MySQL Server 8.0'
$dst = "$pkg\ferramentas\mysql"
New-Item -ItemType Directory "$dst\bin", "$dst\lib" | Out-Null
Get-ChildItem "$my\bin" -File | Where-Object { $_.Name -match '^(mysqld|mysql|mysqladmin|mysqldump)\.exe$' -or ($_.Extension -eq '.dll' -and $_.Name -notmatch 'debug|mysqlrouter') } | Copy-Item -Destination "$dst\bin"
Copy-Item "$my\share" $dst -Recurse
Copy-Item "$my\lib\plugin" "$dst\lib" -Recurse
Copy-Item "$my\LICENSE" $dst
# Bibliotecas do Visual C++ ao lado do mysqld (Windows sem o Redistributable instalado)
Get-ChildItem C:\Windows\System32 -Filter *.dll | Where-Object Name -match '^(vcruntime140(_1)?|msvcp140(_1|_2|_atomic_wait|_codecvt_ids)?|concrt140)\.dll$' | Copy-Item -Destination "$dst\bin"

# rclone
Copy-Item "$env:USERPROFILE\Downloads\rclone-v1.76.0-windows-amd64\rclone-v1.76.0-windows-amd64\rclone.exe" "$pkg\ferramentas\"

"{0:N0} MB" -f ((Get-ChildItem $pkg -Recurse -File | Measure-Object Length -Sum).Sum / 1MB)
