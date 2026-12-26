# ADR-0003: Arquitetura do Assistente Analítico Determinístico e Custo Zero

- **Status:** Aceito
- **Data:** 2026-12-26
- **Item de backlog:** `IA-01` (base para `IA-02`..`IA-06`)

## Contexto

O FitManager precisa oferecer recursos de assistência inteligente (`IA-02`..`IA-06`) para resumir histórico, apontar tendências nos registros e sugerir pontos para revisão humana — mantendo:

1. **Custo zero garantido**, sem assinatura de APIs pagas, sem cartão de crédito e sem risco de cobrança futura.
2. **Isolamento multi-academia** (`ADR-0001`), mantendo o **Administrador da Plataforma** fora dos dados privados.
3. **Privacidade (LGPD / `SEG-06`)**, impedindo envio de dados pessoais ou observações sensíveis para terceiros.
4. **Supervisão humana obrigatória**, impedindo mutação automática de fichas ou prescrições médicas/clínicas.

## Decisão

1. **Motor determinístico local em Java como implementação oficial:** resumos (`IA-02`), cálculo de tendências (`IA-03`) e heurísticas de revisão (`IA-04`) serão executados 100% em Java com matemática determinística (`BigDecimal` e agregações explícitas sobre PostgreSQL), sem custo variável e sem dependência externa.
2. **Port opcional *fail-closed* para enriquecimento futuro:** existe a interface `AssistantSummaryEnhancer` com implementação padrão `NoOpAssistantSummaryEnhancer` e propriedade `fitmanager.assistant.external-provider-enabled=false` (`ASSISTANT_EXTERNAL_PROVIDER_ENABLED`). Qualquer provedor externo futuro exigirá habilitação explícita e revisão de privacidade/custo antes de ser ligado.
3. **Matriz de acesso por papel:**
   - **Profissional:** acesso a `HISTORY_SUMMARY`, `RECORD_TRENDS` e `REVIEW_SUGGESTIONS` para **Alunos** da própria **Academia**.
   - **Aluno:** acesso restrito a `HISTORY_SUMMARY` **somente sobre os próprios registros**, sem `observations` privadas de **Avaliações Físicas** e sem sugestões automáticas de alteração de prescrição.
   - **Administrador da Plataforma:** bloqueado (`403 Forbidden`) de todos os casos de uso analíticos sobre dados privados.
4. **Aprovação humana obrigatória (`IA-05`) e trilha auditável (`IA-06`):** nenhuma sugestão altera **Fichas de Treino** ou **Exercícios Prescritos** diretamente. Toda decisão do **Profissional** (`APPROVED` / `REJECTED`) e seu registro permanecem auditáveis e nunca sobrescrevem o histórico.

## Consequências

- **Positivas:** custo \$0 previsível, latência baixa, respostas 100% reproduzíveis e testáveis, risco zero de vazamento de PII para terceiros ou de cobrança inesperada.
- **Limitações aceitas:** textos gerados são objetivos e baseados em templates determinísticos (sem conversa livre em linguagem natural aberta), o que reduz alucinações e mantém foco operacional.
