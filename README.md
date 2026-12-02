# FitManager

Plataforma web para planejamento e acompanhamento de treinos em
academias.

## Objetivo

Apoiar profissionais na criação de fichas individualizadas e permitir
que alunos consultem e registrem seus treinos, mantendo histórico de
execução e evolução.

## Tecnologias

-   Backend: Java 21 LTS + Spring Boot 3.5.7 + Flyway 11.7.2 + springdoc-openapi 2.8.14 + Maven 3.9.12 (Maven Wrapper `3.3.4`)
-   Frontend: React 19.3.1 + TypeScript 6.0.3 + Vite 8.4.0 + Tailwind CSS 4.3.5 + Vitest 5.1.2
-   Banco de dados: PostgreSQL 16 (`postgres:16-alpine` em desenvolvimento, porta `5435`)
-   Arquitetura: monorepo, monólito modular e API REST

Os comandos completos de execução conjunta serão registrados conforme
`INF-09` e `INF-10` forem concluídos.

## Estrutura

``` text
fitmanager/
  backend/             # API REST Java 21 + Spring Boot 3.5.7 (Maven)
  frontend/            # Aplicação web React 19 + TypeScript 6 + Vite 8
  docs/                # Documentação de produto, regras e backlog
  docker-compose.yml   # Serviços locais (previsto em INF-09)
  README.md
```

## Documentação

-   `docs/CONTEXTO_PROJETO.md`: visão, problema, usuários e escopo.
-   `docs/BACKLOG.md`: épicos, funcionalidades e prioridades.
-   `docs/REGRAS_DE_NEGOCIO.md`: comportamento esperado do produto.
-   `docs/REGRAS_DE_DESENVOLVIMENTO.md`: arquitetura, padrões e fluxo de
    implementação.
-   `AGENTS.md` e `docs/agents/`: fluxo de engenharia, specs locais e
    documentação de domínio (`GLOSSARY.md` e `docs/adr/` sob demanda).

## Estado atual

Projetos base inicializados em `backend/` (`INF-02`, `INF-04`, `INF-05`,
`INF-06`, `INF-07`, `INF-08`) e `frontend/` (`INF-03`, `INF-05`), com PostgreSQL
16 de desenvolvimento na porta `5435`, Flyway `11.7.2` configurado com
`V1__init.sql` (baseline idempotente sem tabelas de domínio antes de
`AUT-01`/`ACA-01`), timestamps em `UTC`, tratamento global de exceções no
padrão `ProblemDetail` (`RFC 9457`), documentação OpenAPI 3 / Swagger UI
(`springdoc-openapi 2.8.14`, habilitada no perfil `dev` e desabilitada por
padrão via `OPENAPI_ENABLED`) e configuração base *fail-closed* no backend.
Próxima etapa prevista: `INF-09` (Docker Compose para serviços locais).

## Configuração

-   **Variáveis de ambiente (`INF-05`):** use [.env.example](.env.example) na raiz (backend e PostgreSQL local, com `SPRING_PROFILES_ACTIVE=dev` para defaults de desenvolvimento e placeholders comentados para variáveis futuras) e [frontend/.env.example](frontend/.env.example) no frontend (apenas variáveis públicas `VITE_*`). Detalhes por módulo em [backend/README.md](backend/README.md) e [frontend/README.md](frontend/README.md).
-   As instruções completas de serviços locais (`INF-09`) e execução passo a passo (`INF-10`) serão preenchidas nos respectivos itens do backlog.
-   Nunca commitar credenciais ou arquivos `.env` reais.
