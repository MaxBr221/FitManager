---
name: run
description: >-
  Executa exatamente um item do backlog do backend (ex.: `/run BACK-001`),
  orquestrando as skills instaladas do projeto (`grill-with-docs`, `domain-modeling`,
  `to-spec`, `to-tickets`, `implement`, `tdd`, `code-review`) e atualizando
  `docs/BACKLOG.md` ao concluir sem avançar para o próximo item.
---

# Executar Item Único do Backlog (`/run BACK-XXX`)

Esta skill garante que cada entrega do backend seja feita **um ticket por vez**, seguindo o fluxo disciplinado das skills instaladas no repositório e mantendo `docs/BACKLOG.md` sempre sincronizado.

## Regras Inegociáveis

1. **Um item por execução:** execute **apenas** o `BACK-XXX` informado no comando. Nunca inicie o próximo item do backlog sem um novo comando explícito do usuário.
2. **Sem duplicação de trabalho:** se o usuário ainda não configurou `docs/agents/` via `/setup-matt-pocock-skills`, siga normalmente usando `docs/BACKLOG.md`, `docs/PROJECT_CONTEXT.md`, `GLOSSARY.md` (se existir) e `docs/adr/` (se existir) — não bloqueie a tarefa por falta de configuração inicial.
3. **Regra de negócio central:** toda matemática financeira (`BigDecimal` em `R$`) e nutricional (Tabela TACO) permanece **100% determinística em Java**. A camada de IA (Gemini) nunca inventa preços nem calorias.
4. **Perguntas sempre com opções clicáveis (`ask_question`):** sempre que precisar entrevistar o usuário (`grill-with-docs` / `grilling`), tirar dúvidas ou confirmar *seams* de teste (`to-spec` / `tdd`), use a ferramenta `ask_question` com alternativas clicáveis (colocando a opção recomendada primeiro com `(Recommended)`), evitando exigir que o usuário digite texto livre quando puder apenas clicar.

---

## Passo a Passo Obrigatório

### 1. Validar o Ticket e Dependências
1. Se o usuário não informou um ID (ou pediu vários de uma vez), pare e peça para escolher **um único** ID de `docs/BACKLOG.md` (ex.: `/run BACK-001`).
2. Leia `docs/BACKLOG.md` e localize o bloco do `BACK-XXX` solicitado.
3. Verifique:
   - Se `Status` já for `CONCLUIDO`, confirme com o usuário antes de refazer ou ajustar algo.
   - Se houver itens listados em `Depende de` ainda como `PENDENTE`, avise o usuário quais dependências faltam e pergunte se deseja executá-las antes ou prosseguir mesmo assim.
4. Atualize o status desse item (na tabela resumo e no bloco detalhado) em `docs/BACKLOG.md` para `EM_ANDAMENTO`.

### 2. Carregar Contexto Vivo do Repositório
Antes de planejar ou codar:
- Leia `docs/PROJECT_CONTEXT.md` nas partes relevantes para o `BACK-XXX`.
- Se existirem, leia `GLOSSARY.md` na raiz e ADRs relevantes em `docs/adr/` (conforme `domain-modeling`), além de `docs/agents/*.md` se `/setup-matt-pocock-skills` já tiver sido executado.
- Inspecione apenas os pacotes Java, migrations Flyway e testes diretamente relacionados ao módulo do ticket.

### 3. Refinamento, Domínio e Especificação (Skills de Desenho)
Avalie o nível de clareza do `BACK-XXX` (e o campo `Refinamento recomendado` em `docs/BACKLOG.md`):

- **Quando houver decisões em aberto, regras ambíguas ou impacto arquitetural relevante:**
  - Ative a skill **`grill-with-docs`** (que usa **`grilling`** + **`domain-modeling`**): faça rodadas objetivas de perguntas numeradas (já com resposta recomendada) até não restar ambiguidade, atualize `GLOSSARY.md` com novos conceitos de domínio e crie um ADR em `docs/adr/` **apenas** quando atender aos 3 critérios da skill `domain-modeling` (difícil de reverter, surpreendente sem contexto e fruto de trade-off real).
  - Em seguida, aplique a skill **`to-spec`** para registrar a especificação e confirmar os *seams* de teste (salvando no tracker configurado em `docs/agents/issue-tracker.md` ou em `.scratch/<back-id>-<slug>/spec.md` se o tracker local não estiver configurado ainda).
  - Só acione **`to-tickets`** se, após a spec, o `BACK-XXX` se mostrar grande demais para uma única entrega e o usuário aprovar quebrá-lo em sub-tickets.
- **Quando o `BACK-XXX` já estiver claro e bem delimitado:**
  - Consulte **`domain-modeling`** apenas se surgir algum termo novo de domínio para incluir em `GLOSSARY.md` ou decisão estrutural que mereça ADR.
  - Siga direto para definir e **confirmar os *seams* de teste com o usuário** antes de escrever os primeiros testes (regra da skill **`tdd`**).

### 4. Implementação com TDD (`implement` + `tdd`)
Siga as skills **`implement`** e **`tdd`**:
1. Trabalhe por **fatias verticais** nos *seams* públicos acordados (evitando acoplamento a detalhes internos ou testes tautológicos).
2. Execute o ciclo **Red → Green** em cada fatia: escreva primeiro o teste falhando que verifica o comportamento esperado, depois implemente o mínimo necessário para fazê-lo passar.
3. Mantenha migrations Flyway imutáveis (sempre crie nova `V<N>__...sql` em vez de editar migrations já existentes), validações com Jakarta Validation e erros no padrão `ProblemDetail` (`GlobalExceptionHandler`).
4. Rode testes pontuais durante a implementação e execute a suíte completa (`mvn test`) ao finalizar.

### 5. Revisão de Código (`code-review`)
Antes de declarar o ticket concluído:
1. Verifique se existe commit base no `git` (`git rev-parse HEAD`).
   - Se já houver commits, execute a skill **`code-review`** comparando `HEAD` / working tree contra o ponto fixo (ex.: `HEAD` ou branch base) nos dois eixos: **Standards** (padrões do repo + baseline de code smells) e **Spec** (aderência aos critérios de aceite do `BACK-XXX`).
   - Se o repositório ainda não tiver nenhum commit inicial (`git init` sem commits), avise o usuário e revise manualmente as mudanças novas nos mesmos dois eixos (**Standards** e **Spec**) verificando todos os critérios de aceite de `docs/BACKLOG.md`.
2. Corrija qualquer problema relevante encontrado na revisão e rode `mvn test` novamente após a última edição.

### 6. Encerramento e Atualização do Backlog
1. Atualize `docs/BACKLOG.md` para o `BACK-XXX`:
   - Altere `Status` para `CONCLUIDO` (na tabela resumo e no bloco do item).
   - Marque os critérios de aceite concluídos (`- [x]`).
   - Adicione uma linha curta `**Concluído em:** YYYY-MM-DD — <resumo objetivo do que foi entregue>`.
2. **Pare aqui.** Não inicie o próximo item do backlog.
3. Entregue ao usuário um resumo claro contendo:
   - O que foi implementado para o `BACK-XXX` e os principais arquivos criados/alterados;
   - Resultado real de `mvn test` após a última edição;
   - Principais pontos da revisão (`code-review`);
   - Quais próximos `BACK-*` ficaram desbloqueados caso ele queira rodar `/run BACK-...` na sequência.
