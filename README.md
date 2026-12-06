# Sistema de Gestão — Loja de Roupas

Sistema web para o dia a dia de uma loja de roupas: produtos com grade, estoque, vendas, caderneta (fiado), contas a pagar, fluxo de caixa e relatórios. Escopo e regras de negócio: [`SPEC.md`](SPEC.md). Situação verificada: [`docs/STATUS.md`](docs/STATUS.md).

## Tecnologias
Java 21, Spring Boot 3.5, Spring Security, JPA, Flyway e MySQL 8 · React 19, TypeScript, Vite e Tailwind CSS 4 · JUnit, Mockito, Vitest e Playwright. Monólito modular; em produção um único `.jar` serve a API e o frontend.

## Requisitos
JDK 21, Node 24 e MySQL 8 (instalado ou por Docker). O Maven vem pelo wrapper.

## Instalar no computador da loja
```powershell
.\scripts\build.ps1            # testa e gera o sistema
.\scripts\instalar-loja.ps1    # pergunta e-mail e senha do administrador
```
Cria o atalho com o nome da loja (`-NomeLoja 'Nome da loja'`; padrão "Loja de Roupas"), inicia com o Windows e faz backup cifrado diário no Google Drive (configure o rclone antes: [docs/BACKUP.md](docs/BACKUP.md)). Detalhes: [docs/IMPLANTACAO.md](docs/IMPLANTACAO.md).

## Executar em desenvolvimento (Windows)
```powershell
# 1ª vez: defina o administrador (senha com 10 ou mais caracteres)
$env:ADMIN_EMAIL = 'voce@sualoja.com'; $env:ADMIN_SENHA = 'uma-senha-longa'
.\scripts\iniciar-dev.ps1      # banco isolado (3307), backend (8080) e frontend (5173)
```
Abra <http://localhost:5173>. Nas próximas vezes, basta `.\scripts\iniciar-dev.ps1`.

O banco de desenvolvimento é uma instância própria em `.local\mysql`, que não interfere no MySQL da máquina (`.\scripts\dev-db.ps1 -Parar` encerra). Com Docker, `docker compose up -d` cria o mesmo banco na porta 3307.

Passo a passo equivalente em qualquer sistema: `docker compose up -d`; `cd backend && ./mvnw spring-boot:run`; `cd frontend && npm ci && npm run dev`.

## Testar o PDV (caixa, modo sem conexão e PWA)
```powershell
$env:ADMIN_EMAIL = 'voce@teste.com'; $env:ADMIN_SENHA = 'uma-senha-longa'   # só na 1ª vez
.\scripts\testar-pdv.ps1 -Compilar     # depois: .\scripts\testar-pdv.ps1
```
Abra <http://localhost:8081>. Checklist completo, dados de exemplo e limitações: [docs/TESTE-PDV.md](docs/TESTE-PDV.md).

## Testes
| O quê | Comando | Precisa de |
|---|---|---|
| Backend (API + MySQL real + concorrência) | `cd backend; .\mvnw.cmd test` | banco na 3307 |
| Frontend (unitários) | `cd frontend; npm test` | — |
| Tipos e build do frontend | `cd frontend; npm run build` | — |
| Jornadas no navegador | `.\scripts\build.ps1 -PularTestes; cd frontend; npx playwright install chromium; npm run e2e` | banco na 3307 |

Os testes usam os schemas `loja_roupas_test` e `loja_roupas_e2e`; a limpeza é recusada em qualquer schema que não termine em `_test`. Defina `JAVA_HOME` para o JDK 21.

## Gerar o artefato
`.\scripts\build.ps1` testa tudo e gera `backend\target\loja-roupas.jar` com o frontend embutido.

## Configuração
| Variável | Uso |
|---|---|
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | banco (obrigatórias no perfil `prod`) |
| `ADMIN_EMAIL`, `ADMIN_SENHA`, `ADMIN_NOME` | cria o administrador quando não há usuários; remova a senha depois |
| `UPLOADS_DIR` | pasta das fotos de produtos |
| `PORT`, `SERVER_ADDRESS` | porta (8080) e endereço (127.0.0.1) |
| `LOJA_NOME` | nome exibido na entrada, na aba e no aplicativo (padrão "Loja de Roupas") |
| `SPRING_PROFILES_ACTIVE=prod` | cookies `Secure`, sem credenciais padrão |
| `APP_DEMO_HABILITADO` | `true` só em teste: libera "Carregar dados de exemplo" (padrão `false`) |

## Documentação
[Funcionalidades](docs/FUNCIONALIDADES.md) · [**Testar o PDV**](docs/TESTE-PDV.md) · [Implantação](docs/IMPLANTACAO.md) · [**Backup e recuperação**](docs/BACKUP.md) · [Arquitetura](docs/ARCHITECTURE.md) · [Decisões](docs/DECISIONS.md) · [Status](docs/STATUS.md) · [Tarefas](docs/TASKS.md) · [Roadmap](docs/ROADMAP.md) · [Changelog](CHANGELOG.md)

## Licença
[MIT](LICENSE).

## Segurança
Relato de vulnerabilidades: [SECURITY.md](SECURITY.md). As senhas em `docker-compose.yml`, `database/dev-init` e nos testes são exclusivas do ambiente local. Nunca versione `.env`, backups ou dados reais de clientes.
