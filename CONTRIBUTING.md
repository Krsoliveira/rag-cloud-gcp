# Como contribuir

Obrigado pelo interesse em contribuir com o **rag-cloud-gcp**. Este guia resume o fluxo de trabalho, as convenções de código e as barreiras de qualidade do projeto.

## Fluxo de branches

- `main` — produção (somente via release `develop` → `main` com *merge commit*, nunca *squash*).
- `develop` — integração e staging (recebe PRs de tarefa por *squash*).
- Branches de tarefa partem sempre da `develop` atualizada:
  - `feat/<numero-issue>-<slug>`
  - `fix/<numero-issue>-<slug>`
  - `refactor/<numero-issue>-<slug>`
  - `docs/<numero-issue>-<slug>`
  - `test/<numero-issue>-<slug>`
  - `chore/<numero-issue>-<slug>`

## Commits e Pull Requests

- Use **Conventional Commits** no título do PR e nos commits (`tipo(escopo): resumo objetivo`).
- Mantenha cada PR pequeno e coeso: uma entrega lógica por PR, alvo de até ~400 linhas alteradas (limite de bloqueio no CI: 800 linhas, salvo justificativa explícita).
- Separe refatorações de mudanças de comportamento.
- Inclua no PR: link da issue (`Closes #<n>`), resumo da mudança, evidência de testes e riscos/rollback.
- Toda mudança de comportamento deve vir acompanhada de testes; bugs exigem teste de regressão que reproduzia a falha antes da correção.
- Atualize `.env.example`, ADRs e documentação no mesmo PR quando o contrato ou a decisão mudar.

## Qualidade e definição de pronto

Antes de abrir um PR, execute e confirme (conforme os módulos disponíveis na branch):

- **Backend (`backend/`):** build, verificação de estilo/formatação, ArchUnit e testes unitários e de integração (Testcontainers com PostgreSQL + `pgvector`).
- **Frontend (`frontend/`):** checagem de tipos, lint, formatação, testes unitários/componentes e build.
- **Telas alteradas:** validação visual em desktop (1280 px) e mobile (390 px), tema claro e escuro.

## Segurança e privacidade

- Nunca commite `.env`, arquivos `credentials*.json`, chaves privadas, tokens ou dados pessoais reais.
- Use exclusivamente dados e documentos fictícios em testes, fixtures, prints e issues.
- Ao relatar uma vulnerabilidade, não publique detalhes exploráveis em issues abertas.
- Para mudanças em autenticação, autorização, schema/migrações, contrato público de API ou infraestrutura, alinhe o plano antes de implementar.
