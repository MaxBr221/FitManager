# FitManager Backend

API REST do FitManager (monólito modular em Java 21 LTS + Spring Boot 3.5.7 + Maven).

## Versões adotadas

- Java: `21` LTS (ambiente verificado com `21.0.9`)
- Spring Boot: `3.5.7`
- Maven: `3.9.12` (Maven Wrapper `3.3.4` em `./mvnw` e `.\mvnw.cmd`)

## Estado atual

Projeto base inicializado em `INF-02` com núcleo mínimo executável (Spring Web, Bean Validation, Actuator restrito ao endpoint `/actuator/health` sem detalhes internos e Spring Boot Test com JUnit 5/Mockito).

Persistência PostgreSQL (`INF-04`), variáveis de ambiente (`INF-05`), Flyway (`INF-06`), tratamento global de exceções (`INF-07`), OpenAPI (`INF-08`), guia completo de execução (`INF-10`) e segurança (`AUT`) entrarão nos próximos tickets.

## Referências

- Arquitetura e convenções: [../docs/REGRAS_DE_DESENVOLVIMENTO.md](../docs/REGRAS_DE_DESENVOLVIMENTO.md)
- Regras de negócio: [../docs/REGRAS_DE_NEGOCIO.md](../docs/REGRAS_DE_NEGOCIO.md)
