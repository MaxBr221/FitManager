# Assistente Analítico do FitManager (`IA-01`)

Documento de definição de casos de uso, permissões, limites técnicos, privacidade e contrato para os itens `IA-02`..`IA-06`.

> **Regra financeira e operacional:** o Assistente Analítico opera **100% em Java de forma determinística e a custo \$0** (`ADR-0003`). Nenhuma API paga, chave externa ou cartão de crédito é necessário. A interface opcional `AssistantSummaryEnhancer` permanece desligada por padrão (`ASSISTANT_EXTERNAL_PROVIDER_ENABLED=false`).

## 1. Casos de uso permitidos

| Caso de uso (`AssistantUseCase`) | Ticket | Descrição | Profissional | Aluno (próprios dados) | Admin Plataforma |
| --- | --- | --- | --- | --- | --- |
| `HISTORY_SUMMARY` | `IA-02` | Resumo factual de sessões, volume, frequência e evolução recente em uma janela (ex.: `7` a `180` dias). | Sim (alunos da academia) | Sim (sem `observations` privadas) | Não (`403`) |
| `RECORD_TRENDS` | `IA-03` | Tendências objetivas nos registros (progressão/platô/queda de carga, aderência, repetições e séries concluídas). | Sim (alunos da academia) | Não | Não (`403`) |
| `REVIEW_SUGGESTIONS` | `IA-04` | Pontos sugeridos para avaliação humana do profissional (ex.: estagnação de carga, baixa frequência, solicitações `EXE-09` pendentes). | Sim (alunos da academia) | Não | Não (`403`) |

## 2. Limites inegociáveis (o que o Assistente **NUNCA** faz)

1. **Nunca altera fichas automaticamente (`IA-05`):** nenhuma criação, edição, liberação ou arquivamento de **Ficha de Treino** ou **Exercício Prescrito** ocorre sem ação explícita e autenticada do **Profissional**.
2. **Nunca emite diagnóstico médico ou clínico:** não interpreta lesões, exames, patologias, dor aguda nem substitui avaliação médica/fisioterapêutica.
3. **Nunca prescreve medicamentos, suplementos ou dietas terapêuticas.**
4. **Nunca cruza dados entre Academias (`ADR-0001`):** toda consulta exige `academyId` resolvido exclusivamente no servidor.
5. **Nunca expõe `observations` privadas de Avaliações Físicas ao Aluno.**
6. **Nunca envia PII para APIs externas** quando `ASSISTANT_EXTERNAL_PROVIDER_ENABLED=false` (padrão obrigatório em produção).
7. **Nunca usa linguagem de certeza absoluta para decisões humanas:** toda sugestão é marcada explicitamente como *auxílio analítico sujeito à revisão humana*.

## 3. Fluxo de aprovação e trilha de decisão (`IA-05` / `IA-06`)

```text
Registros Reais (Sessões / Séries / Avaliações não-privadas)
   └─▶ Motor Determinístico Java (IA-02, IA-03, IA-04)
         └─▶ Sugestão Assistida (status: PENDING_REVIEW)
               └─▶ Revisão Humana Explícita pelo Profissional (IA-05)
                     ├─▶ APPROVED  (registro em trilha IA-06; ficha só muda por ação manual)
                     └─▶ REJECTED  (registro em trilha IA-06 com motivo opcional)
```

## 4. Limites operacionais padrão

- Janela padrão de análise: `30` dias (mínimo `7`, máximo `180` dias).
- Mínimo de sessões para cálculo de tendência: `3` sessões concluídas no período (abaixo disso, informar *dados insuficientes* sem inventar tendência).
- Pacote base no backend: `com.fitmanager.assistant`.
