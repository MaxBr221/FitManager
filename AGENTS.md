## Agent skills

### Issue tracker

Specs e sub-tickets ficam salvos localmente em arquivos markdown dentro de `.scratch/`. Veja `docs/agents/issue-tracker.md`.

### Domain docs

Layout single-context (`GLOSSARY.md` e `docs/adr/` na raiz do repositório). Veja `docs/agents/domain.md`.

### Interação com o usuário

Sempre que precisar fazer perguntas, entrevistas (`grilling` / `grill-with-docs`) ou confirmar *seams* e decisões, utilize a ferramenta interativa `ask_question` trazendo opções clicáveis claras (ex.: Sim / Não / alternativas recomendadas) para que o usuário possa selecionar ou escrever abaixo sem precisar digitar respostas longas no chat.
