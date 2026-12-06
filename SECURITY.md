# Segurança

## Como relatar uma vulnerabilidade
Não abra uma issue pública. Use **Security → Report a vulnerability** (relato privado do GitHub) neste repositório, descrevendo o problema, a versão afetada e como reproduzi-lo. A resposta inicial é dada em até 7 dias.

## Escopo
- Backend (Spring Boot), frontend (React/PWA), scripts de instalação e a ferramenta de backup.
- Fora do escopo: instalações de terceiros, configurações locais (`.env`, `rclone.conf`, `config\loja.json`) e dependências sem correção disponível.

## Boas práticas para quem instala
- Mantenha o sistema escutando só em `127.0.0.1` (padrão). Para acesso pela rede, use o perfil `prod` atrás de HTTPS.
- Nunca versione `.env`, `rclone.conf`, `backup.properties`, a chave de backup nem backups (`*.lbk`).
- Guarde a chave de backup fora do computador e use verificação em duas etapas na conta Google dos backups.
