# FitManager Frontend

Aplicação web do FitManager (React 19.3.1 + TypeScript 6.0.3 + Vite 8.4.0 + Tailwind CSS 4.3.5).

## Versões adotadas

- Node: `v24.14.1` / npm: `11.11.0`
- React / ReactDOM: `19.3.1`
- TypeScript: `6.0.3` (`strict: true`)
- Vite: `8.4.0` (`@vitejs/plugin-react` `6.3.0`)
- Tailwind CSS: `4.3.5` (`@tailwindcss/vite` `4.3.5`)
- Testes de componente: Vitest `5.1.2` + React Testing Library `16.3.3` + `jest-dom` `8.0.0` + `jsdom` `31.0.1`

## Configuração de ambiente

- Variáveis públicas expostas ao cliente Vite devem usar prefixo `VITE_`; o template está em [.env.example](./.env.example) (`VITE_API_BASE_URL`, validada em `src/config/env.ts` com fallback local `http://localhost:8080`).
- Containerização local (`INF-09`): [Dockerfile](./Dockerfile) multi-estágio (`node:24-alpine` + `nginx:1.31.6-alpine` sem `root` com [nginx.conf](./nginx.conf) para fallback SPA) integrado ao perfil opcional `fullstack` do [../docker-compose.yml](../docker-compose.yml) (porta padrão `5173`, recebendo `VITE_API_BASE_URL` no build).

## Estado atual

Projeto base inicializado (`INF-03`, `INF-05`, `INF-09`) com núcleo mínimo compilável, Tailwind CSS v4 aprovado, leitura tipada de `VITE_API_BASE_URL`, `Dockerfile` + `nginx.conf` para perfil `fullstack` no Docker Compose e suíte Vitest inicial.

Guia completo de execução (`INF-10`), ampliação da suíte de testes (`INF-13` / `QUA-08`), roteamento protegido (`AUT-06`), cliente HTTP, formulários (React Hook Form + Zod) e identidade visual (`UX-01`) entrarão nos próximos tickets.

## Referências

- Arquitetura e convenções: [../docs/REGRAS_DE_DESENVOLVIMENTO.md](../docs/REGRAS_DE_DESENVOLVIMENTO.md)
- Regras de negócio: [../docs/REGRAS_DE_NEGOCIO.md](../docs/REGRAS_DE_NEGOCIO.md)
