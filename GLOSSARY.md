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

**Convite de Ativação**:
Credencial temporária de uso único gerada para que um **Usuário** pendente de ativação defina sua senha inicial e ative seu acesso ao FitManager.
_Avoid_: Link permanente, autocadastro, senha provisória

**Escopo de Academia**:
Contexto organizacional ativo determinado exclusivamente pelo sistema a partir da identidade autenticada e de um **Vínculo** ativo com uma **Academia**.
_Avoid_: Filtro de tenant, academia enviada pelo cliente, contexto livre

**Exercício**:
Movimento ou atividade física catalogada no FitManager com nome, atributos opcionais de classificação/demonstração e estado ativo ou inativo para uso em prescrições de treino.
_Avoid_: Atividade avulsa, item sem catálogo

**Exercício Padrão**:
**Exercício** mantido como **Recurso Global Compartilhado**, disponível para leitura por todas as **Academias** e protegido contra alteração ou desativação por elas.
_Avoid_: Exercício público editável, cópia global da academia

**Exercício Personalizado**:
**Exercício** pertencente exclusivamente a uma **Academia** como **Recurso Privado de Academia**, gerenciado e visível apenas dentro do respectivo **Escopo de Academia**.
_Avoid_: Exercício compartilhado entre academias, item padrão local

**Profissional**:
Dono de academia, personal trainer ou instrutor com **Vínculo** ativo em uma ou mais **Academias** para prescrever e acompanhar treinos dentro do respectivo **Escopo de Academia**.
_Avoid_: Professor, coach, personal, treinador

**Recurso Global Compartilhado**:
Elemento disponibilizado para todas as **Academias** (como itens da biblioteca padrão de exercícios), acessível para leitura compartilhada e protegido contra alterações pelas **Academias**.
_Avoid_: Dado público, template do sistema

**Recurso Privado de Academia**:
Dado pertencente exclusivamente a uma **Academia** (como cadastros de **Alunos**, fichas, avaliações e execuções), inacessível e invisível para outras **Academias**.
_Avoid_: Dado local, registro interno

**Usuário**:
Identidade única de autenticação de uma pessoa no FitManager, reunindo e-mail único, credencial de acesso, estado da conta e eventual papel de **Administrador da Plataforma**, separada dos **Vínculos** com **Academias**.
_Avoid_: Conta avulsa, login, perfil operacional

**Vínculo**:
Associação autenticada que liga um **Usuário** a uma **Academia** sob um papel operacional (**Profissional** ou **Aluno**) e estado ativo ou inativo.
_Avoid_: Permissão avulsa, relação implícita, conta
