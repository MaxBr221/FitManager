# FitManager

Plataforma web para planejamento e acompanhamento de treinos em
academias.

## Objetivo

Apoiar profissionais na criação de fichas individualizadas e permitir
que alunos consultem e registrem seus treinos, mantendo histórico de
execução e evolução.

## Tecnologias

-   Backend: Java + Spring Boot
-   Frontend: React + TypeScript
-   Banco de dados: PostgreSQL
-   Arquitetura: monorepo, monólito modular e API REST

As versões e comandos definitivos devem ser registrados após a criação
dos projetos.

## Estrutura

``` text
fitmanager/
  backend/             # API REST Java + Spring Boot (a inicializar em INF-02)
  frontend/            # Aplicação web React + TypeScript (a inicializar em INF-03)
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

Estrutura base do monorepo criada (`INF-01`), com diretórios `backend/`,
`frontend/` e `docs/` prontos para as próximas etapas de fundação
(`INF-02` para Spring Boot/Maven e `INF-03` para React/TypeScript).

## Configuração

As instruções de instalação, variáveis de ambiente e execução serão
preenchidas conforme backend, frontend e Docker Compose forem criados.
Nunca commitar credenciais ou arquivos `.env` reais.
