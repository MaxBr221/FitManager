# FitManager

Domínio de planejamento, prescrição e acompanhamento de treinos em academias com operação preparada para múltiplas **Academias** isoladas.

## Language

**Academia**:
Organização contratante que reúne seus **Profissionais**, **Alunos**, fichas de treino e registros privados dentro do FitManager.
_Avoid_: Organização, tenant, empresa, cliente

**Administrador da Plataforma**:
Papel de governança global responsável por gerenciar **Academias**, configurações globais e **Recursos Globais Compartilhados**, sem acesso padrão a **Recursos Privados de Academia**.
_Avoid_: Superadmin, admin global, dono do sistema

**Aluno**:
Pessoa associada a uma **Academia** que consulta suas fichas liberadas e registra a execução real dos treinos.
_Avoid_: Cliente, estudante, atleta

**Aprovação Humana Explícita**:
Ato autenticado do **Profissional** que confirma ou recusa uma **Sugestão Assistida** antes que qualquer orientação ou mudança operacional seja considerada válida.
_Avoid_: Aplicação automática, decisão da IA

**Assistente Analítico**:
Conjunto determinístico de resumos, tendências e pontos de revisão gerados a custo zero no servidor sobre registros reais do FitManager, sujeito a limites de privacidade e **Aprovação Humana Explícita**.
_Avoid_: Chatbot livre, IA médica, treinador virtual autônomo

**Avaliação Física**:
Registro opcional e restrito do acompanhamento corporal de um **Aluno** dentro de uma **Academia** como **Recurso Privado de Academia**, contendo autor, data, dados biométricos/medidas corporais e observações coletadas apenas quando necessárias.
_Avoid_: Anamnese livre, diagnóstico médico, ficha de treino

**Convite de Ativação**:
Credencial temporária de uso único gerada para que um **Usuário** pendente de ativação defina sua senha inicial e ative seu acesso ao FitManager.
_Avoid_: Link permanente, autocadastro, senha provisória

**Divisão de Treino**:
Subdivisão ordenada de uma **Ficha de Treino** (como Treino A, B, C ou por dias da semana) que agrupa **Exercícios Prescritos** para o acompanhamento do **Aluno**.
_Avoid_: Dia solto, sessão executada, treino realizado

**Escopo de Academia**:
Contexto organizacional ativo determinado exclusivamente pelo sistema a partir da identidade autenticada e de um **Vínculo** ativo com uma **Academia**.
_Avoid_: Filtro de tenant, academia enviada pelo cliente, contexto livre

**Exercício**:
Movimento ou atividade física catalogada no FitManager com nome, atributos opcionais de classificação/demonstração e estado ativo ou inativo para uso em prescrições de treino.
_Avoid_: Atividade avulsa, item sem catálogo

**Exercício Executado**:
Registro real de realização de um **Exercício** dentro de uma **Sessão de Treino** do **Aluno**, preservando a referência ao que foi originalmente prescrito sem alterar o **Exercício Prescrito** na **Ficha de Treino**.
_Avoid_: Exercício prescrito, série isolada, item da biblioteca

**Exercício Padrão**:
**Exercício** mantido como **Recurso Global Compartilhado**, disponível para leitura por todas as **Academias** e protegido contra alteração ou desativação por elas.
_Avoid_: Exercício público editável, cópia global da academia

**Exercício Personalizado**:
**Exercício** pertencente exclusivamente a uma **Academia** como **Recurso Privado de Academia**, gerenciado e visível apenas dentro do respectivo **Escopo de Academia**.
_Avoid_: Exercício compartilhado entre academias, item padrão local

**Exercício Prescrito**:
Configuração específica de um **Exercício** dentro de uma **Divisão de Treino**, definindo ordem, séries, repetições, carga sugerida, descanso e observações sem se confundir com os registros reais de execução.
_Avoid_: Execução realizada, série executada, item livre sem catálogo

**Ficha de Treino**:
Plano estruturado de prescrição criado por um **Profissional** para um **Aluno** dentro de uma **Academia** como **Recurso Privado de Academia**, reunindo objetivo, período, estado de ciclo de vida (`DRAFT`, `RELEASED` atual ou `ARCHIVED` histórico), **Divisões de Treino** e **Exercícios Prescritos**.
_Avoid_: Programa genérico, tabela solta, histórico de execução

**Profissional**:
Dono de academia, personal trainer ou instrutor com **Vínculo** ativo em uma ou mais **Academias** para prescrever e acompanhar treinos dentro do respectivo **Escopo de Academia**.
_Avoid_: Professor, coach, personal, treinador

**Recurso Global Compartilhado**:
Elemento disponibilizado para todas as **Academias** (como itens da biblioteca padrão de exercícios), acessível para leitura compartilhada e protegido contra alterações pelas **Academias**.
_Avoid_: Dado público, template do sistema

**Recurso Privado de Academia**:
Dado pertencente exclusivamente a uma **Academia** (como cadastros de **Alunos**, fichas, avaliações e execuções), inacessível e invisível para outras **Academias**.
_Avoid_: Dado local, registro interno

**Série Executada**:
Registro individual de uma série realizada dentro de um **Exercício Executado**, capturando ordem da série, repetições realizadas, carga utilizada e observações.
_Avoid_: Série prescrita, prescrição alvo, exercício completo

**Sessão de Treino**:
Registro histórico da realização prática de um treino por um **Aluno** dentro de uma **Academia** como **Recurso Privado de Academia** — tipicamente vinculada a uma **Divisão de Treino** de uma **Ficha de Treino** — com início, conclusão ou cancelamento e imutabilidade após encerramento.
_Avoid_: Divisão de treino, ficha planejada, rascunho de prescrição

**Sugestão Assistida**:
Apontamento gerado pelo **Assistente Analítico** para revisão do **Profissional** (com ciclo `PENDING_REVIEW → APPROVED / REJECTED`), que jamais altera **Fichas de Treino** automaticamente.
_Avoid_: Prescrição automática, diagnóstico, ordem do sistema

**Usuário**:
Identidade única de autenticação de uma pessoa no FitManager, reunindo e-mail único, credencial de acesso, estado da conta e eventual papel de **Administrador da Plataforma**, separada dos **Vínculos** com **Academias**.
_Avoid_: Conta avulsa, login, perfil operacional

**Vínculo**:
Associação autenticada que liga um **Usuário** a uma **Academia** sob um papel operacional (**Profissional** ou **Aluno**) e estado ativo ou inativo.
_Avoid_: Permissão avulsa, relação implícita, conta
