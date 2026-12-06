# Status do projeto

**Atualizado em 2026-12-05.** Versão **0.4.6**: MVP completo (SPEC §2), PDV com modo sem conexão, PWA, backup cifrado no Google Drive com teste mensal automático e aviso por e-mail, e instalador para Windows. O nome exibido pelo sistema é definido na instalação (padrão "Loja de Roupas").

Informações operacionais de instalações reais (computadores, contas, credenciais, ocorrências e relatório de auditoria de segurança) ficam fora deste repositório.

## Etapas concluídas
Etapas 1 a 14 do [roadmap](ROADMAP.md), mais o backup cifrado e a recuperação ([BACKUP.md](BACKUP.md)). Guia de teste do PDV: [TESTE-PDV.md](TESTE-PDV.md).

## Funcionalidades implementadas
Todos os módulos do SPEC §2, integrados ao backend e ao MySQL. Detalhes em [FUNCIONALIDADES](FUNCIONALIDADES.md).

## Sistema de demonstração
`scripts\demonstracao.ps1`: sistema separado na porta 8082, com dados fictícios em um banco próprio (`loja_demonstracao`) no MySQL de desenvolvimento, regerados no primeiro uso de cada dia. A conta de acesso é criada pelo script e só existe nesse banco.

## Testes executados
| Verificação | Tipo | Resultado |
|---|---|---|
| `mvnw test` (MySQL 8 real), 05/12/2026 | automatizado | 222 testes, 0 falhas; 10 de backup pulados (sem `RCLONE_EXE`) e executados à parte com rclone 1.76: 10/10 |
| `npm test` (Vitest), 05/12/2026 | automatizado | 47 testes, 0 falhas |
| `npm run build` (TypeScript estrito + Vite) | automatizado | sem erros |
| Playwright/Chromium contra o `.jar` final, 05/12/2026 | automatizado | 28 jornadas, 0 falhas |
| Nome configurável no instalador (pasta e portas isoladas), 05/12/2026 | local | instalação nova com nome acentuado (API, manifesto, atalhos, alerta de backup); atualização de instalação antiga mantém o nome do atalho; atualização comum mantém o nome; `-NomeLoja` troca nome e atalhos sem duplicar |
| Backup de ponta a ponta (JUnit; MySQL e rclone 1.76 reais; remote rclone local de teste) | automatizado | 10/10: backup sem dados legíveis no destino; promoção semanal/mensal; retenção 7/4/6; falha de conexão sem exclusão e com alerta por webhook; falta de espaço; arquivo adulterado recusado; chave errada; upload `.parcial` removido; execução simultânea recusada; teste de restauração; restauração real em banco novo com confirmação |
| Criptografia (JUnit) | automatizado | 13/13: tamanhos-limite, alteração de bytes, truncamento no limite de bloco, troca de blocos, chave errada |
| Retenção e calendário (JUnit) | automatizado | 5/5 |
| Backup com o Google Drive real | real | `verificar`, `executar` (exportado, cifrado, enviado, hash conferido, baixado e decifrado) e `testar-restauracao` em banco temporário |
| Teste mensal e aviso por e-mail (instalação isolada, SMTP falso local, sem Drive), 05/12/2026 | local | tarefas registradas (02h e 10h); e-mail de teste com senha de app sem espaços e cifrada; teste mensal OK com e-mail; no mesmo mês, a tarefa não repete; teste sem backup acessível → e-mail FALHOU; backup diário com falha → e-mail; sem configuração, nenhum envio; acentos em UTF-8 no assunto e no corpo |
| Teste de mutação manual (remoção de bloqueios e estornos) | local | os testes falharam, como esperado |
| Revisão independente de QA / segurança | revisão | corrigidos os itens altos e médios |
| Perfil `prod` | local | sem credenciais não inicia; cookies `Secure`, HSTS e CSP presentes |
| `npm audit` | automatizado | 0 vulnerabilidades |
| `docker compose config` (dev e prod) | local | sintaxe válida |

## Não executado (não declarar como aprovado)
- **Restauração real (destrutiva) a partir do Google Drive:** executada só em ambiente de teste local.
- **Início automático após reiniciar o Windows.**
- **Imagens Docker (app e backup) e Caddy/HTTPS:** não executados; o `infra/Caddyfile` não foi validado pelo binário do Caddy.
- **Instalador em Windows limpo.**
- **Envio real pelo Gmail** (depende da senha de app do usuário) e execução da tarefa do teste mensal pelo Agendador do Windows (validada chamando o script).
- **Firefox, Safari, aparelhos físicos, leitor de código de barras físico** (simulado por teclado).

## Limitações aceitas
- Spring Boot 3.5 (versão 3.5.16), mantido por exigência do SPEC; migração para a linha 4.x planejada.
- Limite de login e sessões ficam em memória (instância única): reiniciar o servidor exige novo login.
- Cancelamento é da venda inteira; trocas e devoluções parciais não estão no SPEC.
- Cartões entram no caixa pelo valor cheio, na data da venda.
- Uma venda retroativa muito antiga amplia o histórico usado na previsão simples.
- A trilha de auditoria pode ser alterada por SQL pelo usuário do banco da aplicação.
- O `rclone.conf` dá acesso para apagar (não para ler) os backups; proteja a conta do computador e use verificação em duas etapas na conta Google.
- Hospedagem gerenciada sem disco persistente exigiria armazenamento de objetos para as fotos (não implementado).
- Na instalação local, o sistema só abre no próprio computador (não no celular).

## Próximas atividades
1. Migração para o Spring Boot 4.
2. Importação do saldo de uma caderneta de papel.
3. Abertura e fechamento de caixa, sangria e suprimento, trocas parciais (fora do SPEC atual; dependem de aprovação).
