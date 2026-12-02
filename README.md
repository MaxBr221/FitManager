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
-   Containers locais: Docker Compose (`postgres:16-alpine` padrão na porta `5435` e perfil opcional `fullstack` com `backend` Java 21 + `frontend` Nginx `1.31.6`)
-   Arquitetura: monorepo, monólito modular e API REST

Os comandos completos de execução conjunta passo a passo serão registrados em
`INF-10`.

## Estrutura

``` text
fitmanager/
  backend/             # API REST Java 21 + Spring Boot 3.5.7 (Maven)
  frontend/            # Aplicação web React 19 + TypeScript 6 + Vite 8
  docs/                # Documentação de produto, regras e backlog
  docker-compose.yml   # Serviços locais (postgres padrão e perfil fullstack)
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
`INF-06`, `INF-07`, `INF-08`, `INF-09`) e `frontend/` (`INF-03`, `INF-05`,
`INF-09`), com PostgreSQL 16 (`postgres:16-alpine`) orquestrado via
`docker-compose.yml` na porta `5435`, perfil opcional `fullstack` (`backend`
Java 21 na `:8080` e `frontend` Vite/Nginx `1.31.6` na `:5173`), Flyway `11.7.2` com
`V1__init.sql`, timestamps em `UTC`, `ProblemDetail` (`RFC 9457`),
OpenAPI 3 / Swagger UI (`springdoc-openapi 2.8.14`) e configuração base
*fail-closed*. Próxima etapa prevista: `INF-10` (README com instruções de
execução).

## Configuração

-   **Variáveis de ambiente (`INF-05`):** use [.env.example](.env.example) na raiz (backend e PostgreSQL local, com `SPRING_PROFILES_ACTIVE=dev` para defaults de desenvolvimento e placeholders comentados para variáveis futuras) e [frontend/.env.example](frontend/.env.example) no frontend (apenas variáveis públicas `VITE_*`). Detalhes por módulo em [backend/README.md](backend/README.md) e [frontend/README.md](frontend/README.md).
-   **Serviços locais (`INF-09`):** o [docker-compose.yml](docker-compose.yml) sobe `postgres` (`postgres:16-alpine`, porta `5435`) por padrão exigindo `POSTGRES_PASSWORD` (política *fail-closed* via `.env` ou ambiente), e disponibiliza `--profile fullstack` (`backend/Dockerfile` + `frontend/Dockerfile`) para executar toda a stack containerizada. O guia passo a passo de execução será consolidado em `INF-10`.
-   Nunca commitar credenciais ou arquivos `.env` reais.
