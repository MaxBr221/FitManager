# ADR-0001: Estratégia de isolamento multi-academia

- **Status:** accepted
- **Data:** 2026-12-02

## Contexto e Decisão

O FitManager iniciará validando o fluxo completo em uma academia, mas precisa nascer estruturalmente preparado para múltiplas **Academias** sem mistura de dados, mantendo suporte futuro a **Profissionais** com múltiplos **Vínculos** e a **Recursos Globais Compartilhados** (biblioteca padrão de exercícios).

Decidimos adotar o modelo **banco e schema compartilhados no PostgreSQL com coluna discriminadora explícita `academia_id` (`UUID`)** e isolamento aplicado na camada de aplicação/repositórios por meio de um **Escopo de Academia** (`AcademyScope`) resolvido exclusivamente no servidor:

1. **Identificadores `UUID`:** chaves primárias de domínio e `academia_id` usam `UUID`, evitando enumeração por sequência numérica entre **Academias**.
2. **Escopo explícito e resolvido no servidor:** o backend nunca confia em `academiaId` enviado pelo cliente sem validação; quando há 1 **Vínculo** ativo, resolve automaticamente; quando há múltiplos **Vínculos** ativos, exige seleção explícita validada contra os vínculos autenticados (`422` se omitida, `403` se inválida ou sem vínculo ativo). O escopo resolvido é passado explicitamente por parâmetro aos serviços e consultas (sem estado `ThreadLocal` mutável).
3. **Política anti-enumeração e separação de recursos globais:** consultas a **Recursos Privados de Academia** filtram obrigatoriamente por identificador + `academia_id`, retornando `404 Not Found` (`ResourceNotFoundException`) quando o recurso pertence a outra academia (`REGRAS_DE_NEGOCIO.md` §10.4). Mutação de **Recurso Global Compartilhado** (`academia_id == null`) a partir de um escopo de academia ou atuação sem vínculo/papel resulta em `403 Forbidden` (`ForbiddenException`).
4. **Administrador da Plataforma isolado:** o papel de governança global gerencia academias e biblioteca padrão compartilhada, sem acesso irrestrito padrão a **Recursos Privados de Academia**.

## Opções Consideradas

- **Banco/schema compartilhados + `academia_id` explícito + escopo resolvido no servidor (escolhida):** menor atrito com Flyway e Spring Data JPA, suporta naturalmente biblioteca padrão compartilhada e profissionais multi-academia, e permite introduzir PostgreSQL Row-Level Security (RLS) posteriormente como defesa em profundidade sem quebrar contratos.
- **PostgreSQL RLS obrigatória desde o MVP (descartada agora):** exige gerenciamento de `SET LOCAL` por transação no pool Hikari, tratamento específico para cache/queries Hibernate, bypass para rotinas globais e maior complexidade operacional antes mesmo das primeiras entidades existirem.
- **Schema separado ou banco por academia (descartada):** multiplica execução de migrations Flyway por **Academia**, dificulta consultas de profissionais multi-academia e complica compartilhamento da biblioteca padrão.

## Consequências

- Todas as futuras tabelas de **Recursos Privados de Academia** (`AUT`, `ACA`, `ALU`, `AVA`, `EXE` personalizados, `TRE`, `ALP`, `EVO`, `SAAS-02`) devem declarar a coluna discriminadora equivalente em inglês técnico adotada no schema PostgreSQL (`academy_id UUID NOT NULL`) com chaves estrangeiras, índices compostos adequados e consultas sempre parametrizadas por `AcademyScope`.
- Entidades com suporte a **Recurso Global Compartilhado** (`EXE`) devem modelar explicitamente `academy_id` nulo apenas para itens padrão e proteger escritas/exclusões pela política de isolamento.
- Todo módulo futuro com escopo de academia deve possuir testes negativos de acesso cruzado entre academias (`SAAS-03`, `QUA-03`) verificando retorno uniforme `404` para IDs estrangeiros e `403` para ausência de vínculo/papel ou mutação de item global.
