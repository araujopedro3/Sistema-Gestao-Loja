-- SOMENTE DESENVOLVIMENTO/TESTE. Cria os schemas locais e o usuário da aplicação.
CREATE DATABASE IF NOT EXISTS loja_roupas      CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS loja_roupas_test CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS loja_roupas_e2e  CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE USER IF NOT EXISTS 'loja_app'@'%' IDENTIFIED BY 'dev_loja_password';
GRANT ALL PRIVILEGES ON loja_roupas.*      TO 'loja_app'@'%';
GRANT ALL PRIVILEGES ON loja_roupas_test.* TO 'loja_app'@'%';
GRANT ALL PRIVILEGES ON loja_roupas_e2e.*  TO 'loja_app'@'%';
CREATE DATABASE IF NOT EXISTS loja_roupas_restaurado_test CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
GRANT ALL PRIVILEGES ON loja_roupas_restaurado_test.* TO 'loja_app'@'%';
