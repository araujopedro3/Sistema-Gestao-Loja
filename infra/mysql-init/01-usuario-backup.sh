#!/bin/bash
# Executado só na primeira inicialização do volume do MySQL: cria o usuário somente leitura do backup.
set -euo pipefail
mysql -u root -p"$MYSQL_ROOT_PASSWORD" <<SQL
CREATE USER IF NOT EXISTS 'loja_backup'@'%' IDENTIFIED BY '${BACKUP_DB_PASSWORD}';
GRANT SELECT, SHOW VIEW, TRIGGER, LOCK TABLES, EVENT ON loja_roupas.* TO 'loja_backup'@'%';
GRANT SHOW_ROUTINE ON *.* TO 'loja_backup'@'%';
SQL
