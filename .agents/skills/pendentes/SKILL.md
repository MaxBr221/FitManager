---
name: pendentes
description: >-
  Mostra o status completo do backlog do backend (`docs/BACKLOG.md`), separando
  itens concluídos, em andamento e pendentes, além de destacar quais já estão
  desbloqueados para executar com `/run BACK-XXX`.
---

# Status do Backlog (`/pendentes`)

Esta skill é **somente leitura**: mostra rapidamente o andamento do projeto sem modificar arquivos nem iniciar nenhuma tarefa.

## Passo a Passo

1. **Ler as fontes atuais:**
   - Leia `docs/BACKLOG.md`.
   - Verifique se existe a pasta `.scratch/` com sub-tickets (`issues/*.md`) em andamento para complementar a visão caso algum item esteja `EM_ANDAMENTO`.

2. **Classificar os itens:**
   - **Base `v0`:** confirme que a base inicial está entregue.
   - **`CONCLUIDO`:** itens finalizados em `docs/BACKLOG.md`.
   - **`EM_ANDAMENTO`:** itens iniciados e ainda não finalizados.
   - **`PENDENTE` — Prontos agora:** itens pendentes cujas dependências (`Depende de`) estão todas concluídas (ou sem dependências).
   - **`PENDENTE` — Bloqueados:** itens pendentes que ainda aguardam outro `BACK-*` ser concluído.
   - *(Se o usuário passar um filtro opcional, como `fase 1` ou `prontos`, filtre a exibição mantendo o resumo geral no topo.)*

3. **Apresentar o relatório em formato objetivo:**
   - **Placar geral:** `X concluídos / Y em andamento / Z pendentes (N total — P% concluído)`.
   - **Seção 1 — Concluídos:** lista ou tabela curta com ID, título e resumo/data (ou informar claramente se nenhum `BACK-*` foi concluído além da base `v0`).
   - **Seção 2 — Em andamento:** exibir apenas se houver itens em `EM_ANDAMENTO` (mostrando eventuais sub-tickets em `.scratch/`).
   - **Seção 3 — Pendentes (separados entre "Desbloqueados agora" e "Aguardando dependência"):** mostrar ID, título, fase e o que bloqueia (quando houver).
   - **Próximos passos sugeridos:** indicar os comandos prontos para rodar (ex.: `/run BACK-001`, `/run BACK-003`).
