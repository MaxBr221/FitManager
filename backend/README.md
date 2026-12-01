# FitManager Backend

API REST do FitManager (monólito modular em Java 21 LTS + Spring Boot 3.5.7 + Maven).

## Versões adotadas

- Java: `21` LTS (ambiente verificado com `21.0.9`)
- Spring Boot: `3.5.7` (Web, Validation, Data JPA, Actuator, Test)
- Banco de dados: PostgreSQL `16` (`postgres:16-alpine` em desenvolvimento, porta `5435`, banco `fitmanager`)
- Maven: `3.9.12` (Maven Wrapper `3.3.4` em `./mvnw` e `.\mvnw.cmd`)
- Testes de integração: Testcontainers `1.21.4` (`postgresql`, requer Docker em execução)

## Estado atual

Projeto base configurado em `INF-02` e `INF-04` com persistência Spring Data JPA conectada ao PostgreSQL (`ddl-auto: validate`, `open-in-view: false`), placeholders JDBC para desenvolvimento (`DB_URL`, `DB_USERNAME`, `DB_PASSWORD`) e suíte validada via Testcontainers contra `postgres:16-alpine`.

Arquivos `.env.example` (e endurecimento de credenciais para produção em `INF-05`), migrations Flyway (`INF-06`), tratamento global de exceções (`INF-07`), OpenAPI (`INF-08`), `docker-compose.yml` (`INF-09`), guia completo de execução (`INF-10`) e segurança (`AUT`) entrarão nos próximos tickets.

## Referências

- Arquitetura e convenções: [../docs/REGRAS_DE_DESENVOLVIMENTO.md](../docs/REGRAS_DE_DESENVOLVIMENTO.md)
- Regras de negócio: [../docs/REGRAS_DE_NEGOCIO.md](../docs/REGRAS_DE_NEGOCIO.md)
