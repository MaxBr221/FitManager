# FitManager Backend

API REST do FitManager (monólito modular em Java 21 LTS + Spring Boot 3.5.7 + Maven).

## Versões adotadas

- Java: `21` LTS (ambiente verificado com `21.0.9`)
- Spring Boot: `3.5.7` (Web, Validation, Data JPA, Actuator, Test)
- Banco de dados: PostgreSQL `16` (`postgres:16-alpine` em desenvolvimento, porta `5435`, banco `fitmanager`)
- Migrations: Flyway `11.7.2` (`flyway-core` + `flyway-database-postgresql` gerenciados pelo Spring Boot `3.5.7`)
- Maven: `3.9.12` (Maven Wrapper `3.3.4` em `./mvnw` e `.\mvnw.cmd`)
- OpenAPI / Swagger UI: `springdoc-openapi` `2.8.14` (`springdoc-openapi-starter-webmvc-ui`, alinhado ao Spring Boot `3.5.7`)
- Testes de integração: Testcontainers `1.21.4` (`postgresql`, requer Docker em execução)

## Configuração de ambiente e banco

- A configuração base (`application.yml`) é *fail-closed* e exige `DB_URL`, `DB_USERNAME` e `DB_PASSWORD`, com suporte opcional a `.env` local (`spring.config.import`).
- O perfil `dev` (`application-dev.yml`) define os defaults locais para desenvolvimento; o template seguro das variáveis está em [../.env.example](../.env.example).
- Migrations SQL ficam em `src/main/resources/db/migration/` com `validate-on-migrate: true`, `baseline-on-migrate: false` e `ddl-auto: validate`. A `V1__init.sql` estabelece apenas uma baseline idempotente (`SELECT 1;`) sem tabelas de domínio antes de `AUT-01` e `ACA-01`. Timestamps seguem padrão `UTC` (`TIMESTAMPTZ` no PostgreSQL e `hibernate.jdbc.time_zone: UTC`).
- Tratamento de erros HTTP padronizado em RFC 9457 (`ProblemDetail` com `timestamp` em UTC e sem exposição de stacktraces ou `rejectedValue`) via `GlobalExceptionHandler` e exceções base em `com.fitmanager.common.exception` (`ResourceNotFoundException`, `ConflictException`, `BusinessRuleException`).
- Documentação OpenAPI 3 / Swagger UI (`OpenApiConfig` em `com.fitmanager.common.config`): metadados da `FitManager API` (`v1`) e esquema de segurança `bearerAuth` (`HTTP` `bearer` `JWT`). Os endpoints `/v3/api-docs` e `/swagger-ui.html` (`/swagger-ui/index.html`) ficam desabilitados por padrão (*fail-closed*, sobrescrita via `OPENAPI_ENABLED`) e habilitados automaticamente no perfil `dev`.
- Containerização local (`INF-09`): [Dockerfile](./Dockerfile) multi-estágio (`eclipse-temurin:21-jdk-alpine` compilando via `./mvnw` + `eclipse-temurin:21-jre-alpine`, usuário não-root) orquestrado pelo perfil opcional `fullstack` do [../docker-compose.yml](../docker-compose.yml), conectando ao serviço `postgres:5432` na rede Compose com healthcheck em `/actuator/health`.

## Estado atual

Projeto base configurado (`INF-02`, `INF-04`, `INF-05`, `INF-06`, `INF-07`, `INF-08`, `INF-09`) com persistência Spring Data JPA, Flyway `11.7.2` validado com `V1__init.sql`, perfil `dev` isolado, tratamento global de exceções (`ProblemDetail`), OpenAPI/Swagger (`springdoc-openapi 2.8.14`), `Dockerfile` para perfil `fullstack` do Docker Compose e suíte validada via Testcontainers contra `postgres:16-alpine`.

Guia completo de execução (`INF-10`) e segurança (`AUT`) entrarão nos próximos tickets.

## Referências

- Arquitetura e convenções: [../docs/REGRAS_DE_DESENVOLVIMENTO.md](../docs/REGRAS_DE_DESENVOLVIMENTO.md)
- Regras de negócio: [../docs/REGRAS_DE_NEGOCIO.md](../docs/REGRAS_DE_NEGOCIO.md)
