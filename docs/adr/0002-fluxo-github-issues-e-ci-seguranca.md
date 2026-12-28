# ADR-0002: Fluxo GitHub com Issues Padronizadas e Pipeline Rígido de CI/Segurança

- **Status:** Aceito
- **Data:** 2026-12-20
- **Decisores:** Kaique Rafael dos Santos Oliveira

## Contexto

O `rag-cloud-gcp` é um projeto de portfólio focado em engenharia de software, Cloud e segurança em aplicação multiusuário. Precisamos de:

1. Rastreabilidade de bugs, funcionalidades, tarefas técnicas e dívidas técnicas por meio de **issues** padronizadas.
2. Pipeline de **integração contínua e segurança rígido** desde o início do projeto, impedindo regressões, vazamento de segredos, vulnerabilidades estáticas/dinâmicas e drift de arquitetura.

## Decisão

### 1. Branch padrão e ciclo de issues
- **`main` como branch padrão** (produção estável para visitantes do repositório público).
- **`develop` como branch de integração e staging**; nunca é apagada.
- PRs de tarefa partem da `develop` atualizada e entram na `develop` via *squash merge*; releases `develop` → `main` entram exclusivamente por *merge commit*.
- **Nota operacional:** como o GitHub fecha issues automaticamente por `Closes #<n>` apenas quando o PR entra na branch padrão (`main`), cada issue entregue na `develop` deve ser fechada explicitamente após o merge (`gh issue close <n> --comment "Entregue na develop via PR #<m>."`).
- Labels padronizadas (tipo, prioridade, área e controle, incluindo `tipo:divida` e `risco:alto`) criadas pelos scripts [`scripts/setup-github-labels.ps1`](../../scripts/setup-github-labels.ps1) e [`scripts/setup-github-labels.sh`](../../scripts/setup-github-labels.sh).

### 2. Matriz das 14 barreiras do CI/Segurança

| # | Barreira | Estado | Implementação |
|---|---|---|---|
| 1 | Build, lint e formato | Ativa | `mvn -B -f backend/pom.xml clean verify` (Spotless + Google Java Format) |
| 2 | Testes (unitário + banco real) | Ativa | JUnit 5 + AssertJ + Testcontainers (`pgvector/pgvector:pg17`) |
| 3 | Cobertura com catraca | Ativa | JaCoCo (`LINE >= 0.70` em `domain.model` e `application.service`) |
| 4 | Segredos | Ativa | Gitleaks (`fetch-depth: 0`, `.gitleaks.toml`) + permissão `pull-requests: read` |
| 5 | SAST | Ativa | Semgrep (`p/java`, `p/owasp-top-ten`, `p/secrets`, `p/security-audit`, `p/dockerfile`) + CodeQL em repo público |
| 6 | Dependências | Ativa | Trivy `fs` (PR e agendado semanal com abertura de issue) + Dependabot (`target-branch: develop`) |
| 7 | Contêiner | Ativa | Hadolint (`backend/Dockerfile`) + Trivy `config` e `image` (`HIGH,CRITICAL`) |
| 8 | Contrato OpenAPI | Planejada (2B) | Será adicionada junto dos endpoints públicos `/api/v1` (comparação com `oasdiff`) |
| 9 | Migração imutável | Ativa | Verificação no job `higiene-do-pr` contra `M`/`D`/`R` em `db/migration/` |
| 10 | Arquitetura | Ativa | ArchUnit (`ArchitectureTest`) no `verify` |
| 11 | Título e commits | Ativa | Job `higiene-do-pr` (Conventional Commits + bloqueio de assinaturas automatizadas) |
| 12 | Higiene dos workflows | Ativa | Actions fixadas por SHA completo (40 chars), `permissions` mínimas, `timeout-minutes`, `concurrency`, zero `continue-on-error` |
| 13 | Tamanho do PR | Ativa | Aviso acima de 400 linhas; bloqueio acima de 800 linhas sem `pr-grande-justificado` |
| 14 | SBOM | Ativa | CycloneDX JSON gerada no Maven (`backend/target/sbom.json`), no CI via `anchore/sbom-action` (validada com `jq`), anexada em releases (`release.yml`) e varrida semanalmente (`seguranca-agendada.yml`) |
| + | DAST | Ativa | OWASP ZAP Baseline (`dast.yml`) em ambiente efêmero (`pgvector` + backend) em `develop`/`main` e semanal |

*Frontend (ESLint, Prettier, `tsc`, Vitest, `npm audit`) entra na barreira 1/2/6 durante o Incremento 2D.*

### 3. Checklist de proteção no GitHub (ao criar o repositório remoto)
- Ativar proteção em `main` e `develop`: PR obrigatório, conversas resolvidas, sem *force push* nem exclusão.
- **Não** exigir histórico linear na `main` (para permitir *merge commit* na release).
- Desligar "apagar branch ao mergear" ou usar branch temporária de release.
- Ativar *Secret Scanning*, *Push Protection* e alertas do Dependabot.
- Marcar como obrigatórios os checks: `backend`, `segredos`, `sast-semgrep`, `container-e-trivy`, `sbom`, `higiene-do-pr` (e `sast-codeql` quando o repositório for público).

## Consequências

- **Positivas:** regressões, segredos, CVEs, violações de arquitetura e erros de Dockerfile/API são barrados antes do merge; issues dão histórico claro de entregas e dívidas.
- **Trade-offs:** PRs ficam mais exigentes e levam alguns minutos a mais no CI; o DAST roda apenas após push em `develop`/`main` e semanalmente para não travar PRs com falsos positivos transitórios ou latência elevada.

## Atualização operacional

O fluxo atual também executa DAST em PRs com ambiente efêmero, testes autenticados de isolamento e ZAP API Scan. As SBOMs da release abrangem aplicações e imagens. Os detalhes e limites dos controles atuais estão em [qualidade e segurança](../qualidade-e-seguranca.md). A matriz acima registra a decisão original.
