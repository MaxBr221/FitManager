# FitManager \| Regras de Desenvolvimento

## 1. Princípios

-   Desenvolver uma funcionalidade por vez.
-   Priorizar clareza, segurança e manutenção.
-   Evitar abstrações prematuras e complexidade desnecessária.
-   Não implementar funcionalidades fora do backlog sem aprovação.
-   Não alterar regras de negócio por conveniência técnica.
-   Não marcar tarefa como concluída sem validação.

## 2. Arquitetura

-   Monorepo com frontend e backend separados.
-   Backend como monólito modular, organizado por domínio.
-   Comunicação frontend/backend por API REST.
-   PostgreSQL como banco relacional principal.
-   Não criar microsserviços no MVP.
-   Manter dependências entre módulos explícitas e simples.

## 3. Stack

### Backend

-   Java (preferencialmente versão LTS compatível com Spring Boot
    escolhido).
-   Spring Boot.
-   Spring Web.
-   Spring Data JPA.
-   Spring Security e JWT.
-   Bean Validation.
-   Flyway.
-   Maven.
-   JUnit 5 e Mockito.

### Frontend

-   React + TypeScript + Vite.
-   React Router.
-   Axios ou cliente HTTP equivalente centralizado.
-   React Hook Form e Zod (ou solução equivalente consistente).
-   Tailwind CSS (v4 aprovado na configuração visual).
-   Vitest e React Testing Library.

### Infraestrutura

-   PostgreSQL.
-   Docker e Docker Compose.
-   OpenAPI/Swagger.
-   Git e GitHub.

Confirmar versões compatíveis e registrar versões efetivamente
utilizadas no README. Não atualizar dependências principais sem avaliar
compatibilidade.

## 4. Estrutura sugerida

``` text
fitmanager/
  backend/
    src/main/java/.../
    src/main/resources/db/migration/
    src/test/java/.../
  frontend/
    src/
      components/
      layouts/
      pages/
      hooks/
      services/
      types/
      schemas/
      utils/
  docs/
  docker-compose.yml
  README.md
```

No backend, organizar por domínio. Exemplo inicial, sujeito à validação:
`academia`, `usuario`, `aluno`, `exercicio`, `ficha`, `treinamento`,
`evolucao`, `avaliacao`, `security` e `common`.

Dentro de cada domínio, criar somente as camadas necessárias
(controller, service, repository, dto, model/entity, mapper). Evitar
criar classes vazias para cumprir um padrão.

## 5. Banco de dados e migrations

1.  Toda alteração de schema deve ser feita por migration Flyway
    versionada.
2.  Não depender de `ddl-auto=update` em ambientes compartilhados ou
    produção.
3.  Usar `ddl-auto=validate` ou configuração equivalente após alinhar
    schema.
4.  Definir chaves estrangeiras, índices e restrições de unicidade com
    critério.
5.  Usar `BigDecimal` para valores decimais que exijam precisão;
    escolher tipos adequados para medidas e cargas.
6.  Definir timestamps e estratégia de fuso horário em UTC
    (`TIMESTAMPTZ` no PostgreSQL e `hibernate.jdbc.time_zone: UTC` no
    Spring/JPA).
7.  Não editar migrations já aplicadas em ambientes compartilhados;
    criar nova migration corretiva.

## 6. Backend

-   Controllers devem cuidar do protocolo HTTP e delegar regras ao
    service.
-   Services concentram regras de negócio e transações.
-   Repositories concentram acesso a dados.
-   Usar DTOs para entrada e saída da API; não expor entidades JPA
    diretamente.
-   Validar entradas com Bean Validation e validações de domínio.
-   Retornar códigos HTTP coerentes.
-   Centralizar tratamento de exceções.
-   Evitar `RuntimeException` genérica para erros esperados de negócio.
-   Usar `@Transactional` nas operações que exigem consistência.
-   Não duplicar regras de autorização em vários pontos sem necessidade;
    centralizar políticas com clareza.

## 7. Segurança e multi-academia

-   Autenticação não substitui autorização.
-   Validar papel, vínculo com academia e propriedade do recurso no
    backend.
-   Nunca confiar em IDs, papéis ou `academiaId` enviados pelo frontend.
-   Garantir que aluno acesse somente seus próprios dados.
-   Garantir que profissional acesse apenas academias às quais está
    vinculado.
-   Criar testes negativos de acesso cruzado entre academias e usuários.
-   Guardar segredos em variáveis de ambiente; não versionar `.env`
    real.
-   Configurar CORS para origens necessárias, sem liberar tudo em
    produção.
-   Não registrar senhas, tokens ou dados pessoais sensíveis nos logs.

## 8. Frontend

-   Usar TypeScript com tipos explícitos para contratos da API.
-   Centralizar chamadas HTTP e tratamento de erros.
-   Separar páginas, componentes reutilizáveis, serviços e validações.
-   Não considerar proteção de rota frontend como mecanismo de segurança
    suficiente.
-   Exibir estados de carregamento, erro, vazio e sucesso.
-   Priorizar fluxo simples e uso em celular para a área do aluno.
-   Não armazenar dados sensíveis desnecessariamente no navegador.

## 9. Testes

-   Criar testes unitários para regras de negócio relevantes.
-   Testar autenticação e autorização.
-   Testar isolamento entre academias.
-   Testar acesso do aluno aos próprios dados.
-   Testar criação, edição e liberação de fichas.
-   Testar registro de execução e preservação de histórico.
-   Testar integrações com PostgreSQL quando necessário.
-   Corrigir testes quebrados antes de encerrar uma tarefa.

## 10. Documentação

-   Manter README com pré-requisitos, configuração e comandos de
    execução.
-   Documentar endpoints por OpenAPI.
-   Atualizar backlog ao concluir itens.
-   Registrar decisões arquiteturais relevantes em `docs/adr/` e
    termos de domínio em `GLOSSARY.md` (conforme `AGENTS.md` e
    `docs/agents/domain.md`), criando esses arquivos sob demanda.
-   Documentar variáveis de ambiente em `.env.example`, sem valores
    secretos.

## 11. Fluxo obrigatório de cada tarefa

1.  Ler o contexto, backlog e regras relacionadas.
2.  Inspecionar o código existente antes de modificar.
3.  Explicar entendimento do requisito e critérios de aceite.
4.  Identificar dependências e arquivos que serão afetados.
5.  Propor a implementação mínima.
6.  Aguardar autorização quando a tarefa exigir decisão de produto ou
    arquitetura.
7.  Implementar apenas o escopo aprovado.
8.  Executar testes e validações relevantes.
9.  Atualizar documentação e backlog.
10. Entregar relatório com:

-   o que foi implementado;
-   arquivos criados/alterados;
-   endpoints e regras adicionadas;
-   testes executados e resultados;
-   decisões tomadas e pendências;
-   próxima tarefa recomendada.

## 12. Regras para o agente de desenvolvimento

-   Não implementar o projeto inteiro de uma vez.
-   Não inventar requisitos quando houver dúvida: perguntar.
-   Não substituir tecnologias definidas sem aprovação.
-   Não apagar código ou dados existentes sem explicar o impacto e obter
    autorização.
-   Não adicionar bibliotecas sem justificar sua necessidade.
-   Não afirmar que testes passaram sem executá-los.
-   Na primeira execução, apenas analisar os documentos e o repositório,
    apontar inconsistências e propor a estrutura e a primeira etapa. Não
    implementar até receber autorização explícita.
