# FitManager \| Regras de Negócio

Este documento descreve o comportamento esperado do produto. Quando uma
regra ainda depender de decisão do responsável pelo produto, ela está
marcada como **A definir** e não deve ser inventada durante a
implementação.

## 1. Academia e isolamento

1.  Todo aluno pertence a uma academia.
2.  Um profissional deve possuir vínculo ativo com a academia para
    operar seus dados.
3.  Um profissional poderá, futuramente, estar vinculado a mais de uma
    academia.
4.  Dados privados de uma academia não podem ser acessados por outra.
5.  O backend deve determinar o escopo da academia a partir da
    identidade e dos vínculos autenticados. Não confiar em `academiaId`
    enviado pelo frontend como prova de autorização.
6.  Antes de habilitar várias academias em produção, implementar e
    testar isolamento em todas as consultas, comandos e relacionamentos.

## 2. Usuários e papéis

1.  Usuário representa a identidade de autenticação.
2.  Perfis e vínculos determinam o que a pessoa pode fazer.
3.  Papéis iniciais: administrador da plataforma, profissional e aluno.
4.  O backend valida permissões em cada operação.
5.  Desativar uma conta impede novos acessos, mas não apaga
    automaticamente registros históricos.
6.  O ingresso inicial ocorre por pré-cadastro e **Convite de Ativação**
    com token temporário de uso único gerado por profissional autorizado
    ou administrador da plataforma (sem autocadastro aberto em academias);
    a pessoa convidada define sua senha pelo token para ativar o acesso,
    e usuários já ativos recebem apenas o novo vínculo sem redefinir senha.

## 3. Alunos

1.  O aluno deve estar associado a uma academia.
2.  O aluno pode consultar somente os próprios dados, fichas e
    registros.
3.  O profissional só pode consultar e gerenciar alunos dentro do escopo
    de academia autorizado.
4.  Desativar aluno não deve apagar fichas nem histórico.
5.  Objetivo, experiência, disponibilidade e observações devem ser
    registrados apenas quando necessários ao acompanhamento.
6.  Dados de saúde, medidas e restrições exigem acesso restrito,
    finalidade clara e tratamento cuidadoso.

## 4. Exercícios

1.  Um exercício possui nome e pode ter grupo muscular, equipamento,
    descrição e URL de demonstração.
2.  Exercícios padrão podem ser compartilhados entre academias.
3.  Exercícios personalizados pertencem à academia que os criou.
4.  Uma academia não pode alterar ou excluir um exercício padrão
    compartilhado.
5.  Desativar um exercício não deve invalidar fichas históricas que já o
    utilizam.
6.  A curadoria, cadastro e atualização da biblioteca padrão
    compartilhada (**Exercício Padrão**) são exclusivos do
    **Administrador da Plataforma**; a carga inicial nasce versionada
    em migration e novas inclusões ou revisões ocorrem via API
    administrativa dedicada, sem acesso de escrita das academias.

## 5. Fichas e treinos

1.  Uma ficha pertence a um aluno e é criada por um profissional
    autorizado.
2.  Uma ficha pode conter vários treinos/dias (por exemplo, A, B e C).
3.  Cada treino contém exercícios ordenados.
4.  Cada exercício prescrito pode conter séries, repetições, carga
    sugida, descanso e observações.
5.  A ficha pode permanecer em rascunho até ser liberada.
6.  O aluno só visualiza como ficha atual uma ficha liberada e vigente.
7.  Uma ficha nova pode substituir a anterior como atual, mas a anterior
    deve permanecer no histórico.
8.  Alterações relevantes devem preservar o que foi prescrito e
    executado anteriormente.
9.  O aluno não pode alterar a prescrição. Ele registra a execução real
    em registros próprios.
10. **A definir:** regras exatas de validade, expiração e coexistência
    de fichas.

## 6. Execução do treino

1.  O aluno inicia uma sessão baseada em um treino disponível em sua
    ficha.
2.  O registro de execução deve ser separado da prescrição.
3.  Para cada série, o aluno pode registrar carga e repetições
    realizadas.
4.  O aluno pode concluir exercícios e finalizar a sessão.
5.  O histórico deve registrar data e estado da sessão.
6.  O aluno consulta somente seus próprios registros.
7.  O profissional autorizado pode consultar registros dos alunos sob
    sua responsabilidade.
8.  No MVP, sessões já finalizadas (`COMPLETED`) ou canceladas
    (`CANCELLED`) são imutáveis para preservar a integridade histórica
    dos registros de execução (sem edição ou cancelamento retroativo após
    o encerramento).

## 7. Acompanhamento

1.  O profissional pode consultar histórico e evolução dos alunos
    autorizados.
2.  Indicadores de frequência e carga devem ser calculados a partir dos
    registros reais, não apenas da prescrição.
3.  Alertas de ficha que pode precisar de revisão são informativos.
4.  O sistema não deve alterar automaticamente a ficha com base em
    indicadores ou IA.

## 8. Avaliações

1.  Avaliações físicas são opcionais no MVP.
2.  Cada avaliação deve ter autor, aluno e data.
3.  Medidas e observações só devem ser coletadas quando houver
    finalidade legítima para o acompanhamento.
4.  O acesso às avaliações deve ser restrito.
5.  **A definir:** campos exatos, periodicidade e consentimentos
    necessários.

## 9. Inteligência artificial

1.  A IA é recurso futuro de apoio ao profissional.
2.  Pode resumir histórico e destacar tendências dos registros.
3.  Não pode diagnosticar, prescrever ou substituir avaliação
    profissional.
4.  Não pode alterar ou liberar ficha sem ação explícita do
    profissional.
5.  Sugestões devem ser identificadas como sugestões e ter origem
    rastreável.

## 10. Integridade e histórico

1.  Não apagar fisicamente registros importantes apenas para representar
    desativação; preferir estado/inativação quando apropriado.
2.  Operações que alterem ficha ou finalizem execução devem preservar
    consistência transacional.
3.  IDs recebidos do cliente devem sempre ser verificados quanto à
    existência, vínculo e autorização.
4.  Erros de autorização não devem revelar se recursos privados de outra
    academia existem.
