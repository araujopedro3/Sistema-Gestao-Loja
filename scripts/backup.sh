#!/bin/sh
# Ferramenta de backup em Linux/macOS sem Docker. Ex.: ./scripts/backup.sh verificar --config /etc/loja/backup.properties
# Agendamento por cron (se disponível): 0 2 * * * /caminho/scripts/backup.sh executar --config /etc/loja/backup.properties
set -eu
JAR="${LOJA_JAR:-$(dirname "$0")/../backend/target/loja-roupas.jar}"
exec java -Dloader.main=br.com.lojaderoupas.backup.FerramentaBackup -cp "$JAR" org.springframework.boot.loader.launch.PropertiesLauncher "$@"
