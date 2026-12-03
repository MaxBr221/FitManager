# FitManager Backend

API REST do FitManager (monólito modular em Java 21 LTS + Spring Boot 3.5.7 + Maven).

## Versões adotadas

- Java: `21` LTS (ambiente verificado com `21.0.9`)
- Spring Boot: `3.5.7` (Web, Validation, Data JPA, Actuator, Test)
- Banco de dados: PostgreSQL `16` (`postgres:16-alpine` em desenvolvimento, porta `5435`, banco `fitmanager`)
- Migrations: Flyway `11.7.2` (`flyway-core` + `flyway-database-postgresql` gerenciados pelo Spring Boot `3.5.7`)
- Maven: `3.9.12` (Maven Wrapper `3.3.4` em `./mvnw` e `.\mvnw.cmd`)
- OpenAPI / Swagger UI: `springdoc-openapi` `2.8.14` (`springdoc-openapi-starter-webmvc-ui`, alinhado ao Spring Boot `3.5.7`)
- Testes e cobertura: JUnit 5 + Mockito + Testcontainers `1.21.4` (`postgresql`, requer Docker em execução) + JaCoCo `0.8.14` (`jacoco-maven-plugin`)

## Configuração de ambiente e banco

- A configuração base (`application.yml`) é *fail-closed* e exige `DB_URL`, `DB_USERNAME` e `DB_PASSWORD`, com suporte opcional a `.env` local (`spring.config.import` a partir da pasta atual ou da raiz `../.env`).
- O perfil `dev` (`application-dev.yml`) define os defaults locais para desenvolvimento; o template seguro das variáveis está em [../.env.example](../.env.example).
- Migrations SQL ficam em `src/main/resources/db/migration/` com `validate-on-migrate: true`, `baseline-on-migrate: false` e `ddl-auto: validate`. A `V1__init.sql` estabelece apenas uma baseline idempotente (`SELECT 1;`) sem tabelas de domínio antes de `AUT-01` e `ACA-01`. Timestamps seguem padrão `UTC` (`TIMESTAMPTZ` no PostgreSQL e `hibernate.jdbc.time_zone: UTC`).
- Tratamento de erros HTTP padronizado em RFC 9457 (`ProblemDetail` com `timestamp` em UTC e sem exposição de stacktraces ou `rejectedValue`) via `GlobalExceptionHandler` e exceções base em `com.fitmanager.common.exception` (`ResourceNotFoundException`, `ConflictException`, `BusinessRuleException`).
- Documentação OpenAPI 3 / Swagger UI (`OpenApiConfig` em `com.fitmanager.common.config`): metadados da `FitManager API` (`v1`) e esquema de segurança `bearerAuth` (`HTTP` `bearer` `JWT`). Os endpoints `/v3/api-docs` e `/swagger-ui.html` (`/swagger-ui/index.html`) ficam desabilitados por padrão (*fail-closed*, sobrescrita via `OPENAPI_ENABLED`) e habilitados automaticamente no perfil `dev`.
- Containerização local (`INF-09`): [Dockerfile](./Dockerfile) multi-estágio (`eclipse-temurin:21-jdk-alpine` compilando via `./mvnw` + `eclipse-temurin:21-jre-alpine`, usuário não-root `fitmanager`) orquestrado pelo perfil opcional `fullstack` do [../docker-compose.yml](../docker-compose.yml), conectando ao serviço `postgres:5432` na rede Compose com healthcheck em `/actuator/health`.
- Logs estruturados sem dados sensíveis (`INF-11`): [logback-spring.xml](./src/main/resources/logback-spring.xml) + `com.fitmanager.common.logging` emitem JSON estruturado nativo do Spring Boot `3.5` (`FitManagerStructuredLogFormatter`) fora do perfil `dev` e formato legível com `requestId` em `dev` (alternável via `LOG_FORMAT`). `SensitiveDataMasker` mascara tokens (`Bearer`/`Basic`), credenciais (`password`/`senha`/`secret`/`token`/`jwt`/`apiKey`/`cookie`), CPF e e-mails em mensagens, stacktraces e MDC/chaves; `RequestLoggingFilter` valida/propaga `X-Request-Id` e registra metadados seguros por requisição (`/actuator/health` em `DEBUG`).

## Execução local

Com Java `21` instalado e o PostgreSQL em execução (na raiz, `docker compose up -d --wait` exige `.env` ou `POSTGRES_PASSWORD` definida na sessão):

- **Com `.env` configurado na raiz** (`../.env` importado automaticamente):
  - Linux / macOS / Git Bash: `./mvnw spring-boot:run`
  - Windows PowerShell: `.\mvnw.cmd spring-boot:run`
- **Sem `.env` local** (apenas contra um PostgreSQL já inicializado na porta `5435` com usuário/senha padrão `fitmanager` — por exemplo, subindo o Compose com `POSTGRES_PASSWORD=fitmanager` na sessão; note que o exemplo `../.env.example` usa outro placeholder):
  - Linux / macOS / Git Bash: `./mvnw spring-boot:run -Dspring-boot.run.profiles=dev`
  - Windows PowerShell: `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=dev"`

Endpoints disponíveis após inicializar (`SERVER_PORT` padrão `8080`):

- Healthcheck: `http://localhost:8080/actuator/health`
- Swagger UI (perfil `dev` ou `OPENAPI_ENABLED=true`): `http://localhost:8080/swagger-ui.html`
- OpenAPI 3 JSON: `http://localhost:8080/v3/api-docs`

## Testes e empacotamento

Os testes de integração usam Testcontainers e exigem Docker em execução. O roteiro completo da raiz está em [../README.md](../README.md).

- **Executar suíte completa:**
  - Linux / macOS / Git Bash: `./mvnw test` (ou `./mvnw clean test`)
  - Windows PowerShell: `.\mvnw.cmd test` (ou `.\mvnw.cmd clean test`)
- **Executar somente testes unitários/slice sem Docker (`@Tag("unit")`):**
  - Linux / macOS / Git Bash: `./mvnw test -Dgroups=unit`
  - Windows PowerShell: `.\mvnw.cmd test "-Dgroups=unit"`
- **Executar verificação completa com relatório JaCoCo (`target/site/jacoco/`):**
  - Linux / macOS / Git Bash: `./mvnw -B verify`
  - Windows PowerShell: `.\mvnw.cmd -B verify`
- **Gerar JAR executável (sem executar a suíte de testes):**
  - Linux / macOS / Git Bash: `./mvnw package -DskipTests`
  - Windows PowerShell: `.\mvnw.cmd package -DskipTests`

Os testes de integração com banco usam a meta-anotação `@IntegrationTest` (`com.fitmanager.support`) com `FITMANAGER_DOTENV_IMPORT=""`, evitando interferência de arquivos `.env` locais.

## Estado atual

Projeto base configurado (`INF-02`, `INF-04`, `INF-05`, `INF-06`, `INF-07`, `INF-08`, `INF-09`, `INF-10`, `INF-11`, `INF-12`, `INF-13`) com persistência Spring Data JPA, Flyway `11.7.2` validado com `V1__init.sql`, perfil `dev` isolado, tratamento global de exceções (`ProblemDetail`), OpenAPI/Swagger (`springdoc-openapi 2.8.14`), logs estruturados com mascaramento (`INF-11`), `Dockerfile` para perfil `fullstack` do Docker Compose, pipeline de CI (`.github/workflows/ci.yml`), meta-anotação `@IntegrationTest` com tags `unit`/`integration` + JaCoCo `0.8.14` e suíte validada via Testcontainers contra `postgres:16-alpine`.

Segurança e domínio inicial (`AUT-01`+) entrarão nos próximos tickets.

## Referências

- Arquitetura e convenções: [../docs/REGRAS_DE_DESENVOLVIMENTO.md](../docs/REGRAS_DE_DESENVOLVIMENTO.md)
- Regras de negócio: [../docs/REGRAS_DE_NEGOCIO.md](../docs/REGRAS_DE_NEGOCIO.md)
