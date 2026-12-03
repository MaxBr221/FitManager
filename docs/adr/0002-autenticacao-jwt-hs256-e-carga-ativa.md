# ADR-0002: Autenticação JWT HS256 com recarga do usuário e vínculos ativos

- **Status:** accepted
- **Data:** 2026-12-03

## Contexto e Decisão

O FitManager precisa autenticar requisições REST de forma *stateless* via Bearer JWT (`AUT-03`), ao mesmo tempo em que garante efeito imediato quando um **Usuário**, **Vínculo** ou **Academia** é desativado (`REGRAS_DE_NEGOCIO.md` §§1.2, 2.5) e evita depender de listas de permissões estáticas em claims antes da implementação futura de revogação (`AUT-11`).

Decidimos emitir JWTs assinados em `HS256` via `NimbusJwtEncoder`/`NimbusJwtDecoder` (`spring-boot-starter-oauth2-resource-server`) carregando apenas claims de identidade mínima (`iss`, `sub` = `userId`, `email`, `jti`, `iat`, `exp` padrão de `1h` configurável) e validar a chave `JWT_SECRET` (`>= 32` bytes UTF-8) em modo *fail-closed* fora do perfil `dev`. A cada requisição Bearer validada, o conversor de segurança recarrega o **Usuário** e seus **Vínculos** ativos a partir do servidor para construir o `AuthenticatedUser`, rejeitando imediatamente contas inativas ou pendentes com `401 Unauthorized` (`ProblemDetail`).

## Opções Consideradas

- **JWT mínimo com recarga de estado ativo por requisição (escolhida):** bloqueia imediatamente contas e vínculos desativados sem esperar a expiração de `1h` e mantém a fonte de verdade de papéis/academias sempre atualizada no servidor até eventual camada de cache/revogação em `AUT-11`.
- **JWT 100% *stateless* com papéis e academias embutidos nas claims (descartada agora):** economiza consulta ao banco por requisição, mas manteria usuários ou vínculos desativados operando até o vencimento do token e exigiria reemissão a cada mudança de vínculo.

## Consequências

- Endpoints protegidos recebem `AuthenticatedUser` atualizado via `@AuthenticationPrincipal` com `userId`, `platformAdmin` e lista atual de **Vínculos** ativos, pronto para consumo de `AUT-05`, `ACA` e `SAAS-02`.
- Requisições sem token válido ou com conta desativada retornam `401 Unauthorized` uniforme em RFC 9457 `ProblemDetail` (`WWW-Authenticate: Bearer`).
- O segredo `JWT_SECRET` é obrigatório fora do perfil `dev`; testes de integração isolados em `@IntegrationTest` fornecem segredo de teste explícito.
