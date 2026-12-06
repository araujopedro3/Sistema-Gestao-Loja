# Como iniciar o desenvolvimento

## O que fazer
1. Extraia este ZIP em uma pasta local, por exemplo `Projetos/Sistema-Loja`.
2. Abra a pasta `sistema-loja-roupas` no VS Code, IntelliJ ou terminal.
3. Abra o terminal **na raiz da pasta**, onde estão `SPEC.md` e `CLAUDE.md`.
4. Execute `claude`.
5. Se o Claude Code solicitar autenticação, conclua o login no próprio terminal.
6. Cole o prompt abaixo. Mantenha o terminal aberto enquanto o Claude trabalha.

## Prompt inicial

Leia integralmente `CLAUDE.md`, `SPEC.md`, `README.md` e os documentos existentes em `docs/`. Inspecione toda a estrutura atual e identifique o que já existe, o que está incompleto e o que falta.

Use as skills locais de `.claude/skills/` como procedimentos de trabalho e os agentes de `.claude/agents/` para tarefas especializadas. Antes de delegar, verifique os arquivos e responsabilidades dos agentes. Você é responsável por revisar e integrar todo trabalho delegado.

Apresente primeiro um plano técnico resumido, dividido em etapas, com dependências, riscos e critérios de aceite. Em seguida, comece imediatamente a implementação e avance automaticamente entre as etapas quando os testes e critérios forem atendidos. Não pare após o planejamento nem crie apenas arquivos vazios.

Você tem autonomia para decisões técnicas rotineiras, respeitando o SPEC.md. Não solicite que eu programe, crie arquivos, configure dependências ou execute comandos técnicos. Solicite aprovação somente para mudanças significativas de escopo, custos, credenciais/contas externas, publicação em produção ou ações irreversíveis/risco relevante aos dados.

Implemente funcionalidades reais, integradas ao backend e banco. Execute testes, builds e validações; corrija os problemas encontrados. Não declare algo concluído sem evidência de teste. Não faça push, deploy, exclusão de dados ou operações destrutivas sem minha autorização.

Mantenha README.md, CHANGELOG.md e os documentos de planejamento/status atualizados. Ao concluir cada etapa, apresente um relatório resumido e continue trabalhando sem aguardar minha resposta quando não houver decisão pendente.

Comece agora.
