# FitManager

Plataforma web para planejamento e acompanhamento de treinos em
academias.

## Objetivo

Apoiar profissionais na criação de fichas individualizadas e permitir
que alunos consultem e registrem seus treinos, mantendo histórico de
execução e evolução.

## Tecnologias

-   Backend: Java 21 LTS + Spring Boot 3.5.7 + Maven 3.9.12 (Maven Wrapper `3.3.4`)
-   Frontend: React 19.3.1 + TypeScript 6.0.3 + Vite 8.4.0 + Tailwind CSS 4.3.5 + Vitest 5.1.2
-   Banco de dados: PostgreSQL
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

Projetos base inicializados em `backend/` (`INF-02`: Java 21 LTS,
Spring Boot 3.5.7, Maven Wrapper) e `frontend/` (`INF-03`: React 19,
TypeScript 6.0.3, Vite 8, Tailwind CSS v4 e Vitest). Próximas etapas da
fundação cobrem PostgreSQL (`INF-04`), variáveis de ambiente (`INF-05`),
Flyway (`INF-06`) e guia completo de execução (`INF-10`).

## Configuração

As instruções completas de instalação, variáveis de ambiente e execução
serão preenchidas nos itens `INF-05`, `INF-09` e `INF-10` do backlog.
Nunca commitar credenciais ou arquivos `.env` reais.
