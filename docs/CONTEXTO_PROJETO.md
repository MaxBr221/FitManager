# FitManager \| Contexto do Projeto

## 1. Visão geral

FitManager é uma plataforma web para organizar o planejamento e o
acompanhamento de treinos em academias. O primeiro cenário de validação
é uma academia de bairro que atualmente orienta muitos alunos
presencialmente, sem fichas de treino ou histórico organizado.

O sistema deve profissionalizar esse processo sem substituir o personal
trainer. A ferramenta apoia o profissional na criação das fichas e
permite que o aluno consulte e registre a execução dos treinos.

## 2. Problema

Atualmente, orientações podem ser passadas verbalmente e variar conforme
a disponibilidade do dono ou do profissional. Isso dificulta: - manter
uma prescrição organizada para cada aluno; - saber quais exercícios,
séries e repetições foram definidos; - acompanhar cargas e frequência ao
longo do tempo; - consultar o histórico de treinos e revisar fichas.

## 3. Objetivo do produto

Construir uma aplicação simples, responsiva e segura que permita: 1. ao
profissional cadastrar e acompanhar alunos; 2. criar fichas
individualizadas e organizar treinos por dia; 3. disponibilizar as
fichas aos alunos; 4. ao aluno consultar seu treino pelo celular; 5.
registrar o que realmente executou; 6. ao profissional acompanhar
histórico e evolução.

## 4. Usuários e perfis

-   **Administrador da plataforma:** responsável pela operação do
    produto SaaS, academias e configurações globais. Recursos comerciais
    podem ficar para uma fase futura.
-   **Profissional:** dono, personal trainer ou profissional autorizado
    pela academia. Gerencia alunos, exercícios e fichas, e acompanha
    registros.
-   **Aluno:** consulta a própria ficha e registra a execução dos
    treinos.

O modelo de identidade deve permitir que uma pessoa tenha um usuário de
acesso e um ou mais vínculos/perfis, sem presumir que toda conta seja
exclusivamente de aluno ou profissional.

## 5. Escopo do MVP

-   autenticação e autorização;
-   cadastro e gestão básica de academia/profissionais;
-   cadastro e gestão de alunos;
-   biblioteca de exercícios;
-   criação, edição e liberação de fichas;
-   área do aluno responsiva;
-   registro de execução e histórico;
-   visão básica de acompanhamento para o profissional.

## 6. Fora do escopo inicial

-   cobrança, planos e assinaturas SaaS;
-   aplicativo mobile nativo;
-   upload e processamento próprio de vídeos;
-   prescrição autônoma por inteligência artificial;
-   microsserviços;
-   integrações complexas com dispositivos ou wearables.

## 7. Vídeos dos exercícios

Na primeira versão, armazenar apenas uma URL de vídeo confiável (por
exemplo, um vídeo incorporável do YouTube). Não armazenar o arquivo de
vídeo no PostgreSQL. O sistema deve tratar URLs inválidas ou
indisponíveis de forma adequada.

## 8. Inteligência artificial futura

Uma possível evolução é um assistente para o profissional, capaz de
resumir o histórico e apontar informações que merecem avaliação. A IA
não deve prescrever, alterar ou liberar fichas autonomamente. Qualquer
decisão de treinamento deve permanecer sob responsabilidade do
profissional.

## 9. Plataforma e tecnologias

-   Monorepo;
-   Backend: Java + Spring Boot;
-   Banco de dados: PostgreSQL;
-   Frontend: React + TypeScript;
-   API REST.

Sugestão inicial: React com Vite, Maven no backend, Flyway para
migrations, Spring Security com JWT e Docker Compose para ambiente
local. Confirmar versões compatíveis antes de iniciar a implementação.

## 10. Diretrizes de produto

-   Priorizar facilidade de uso para uma academia pequena.
-   Não implementar funcionalidades só porque são tecnicamente
    interessantes.
-   A experiência do aluno deve funcionar bem em telas de celular.
-   Preservar histórico quando uma ficha for alterada ou substituída.
-   O profissional é responsável pela prescrição.
-   Construir primeiro um MVP utilizável e validar com a academia antes
    de ampliar o produto.

## 11. Estratégia de evolução

O primeiro objetivo é validar o fluxo completo em uma academia. A
arquitetura pode ser preparada para várias academias, mas recursos de
comercialização SaaS devem ficar para depois. A estratégia multi-tenant
e o nível de isolamento precisam ser definidos e revisados antes de
expor o sistema a mais de uma academia.
