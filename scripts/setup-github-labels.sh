#!/usr/bin/env bash
set -euo pipefail

# Cria ou atualiza de forma idempotente as labels padronizadas do repositorio via GitHub CLI.

labels=(
  "tipo:bug|d73a4a|Algo nao funciona como deveria"
  "tipo:feature|0e8a16|Funcionalidade nova"
  "tipo:tecnica|5319e7|Refatoracao, infra ou CI"
  "tipo:docs|0075ca|Documentacao"
  "tipo:divida|fbca04|Divida tecnica registrada"
  "prio:P0|b60205|Producao quebrada, dado em risco ou seguranca critica"
  "prio:P1|d93f0b|Fluxo importante bloqueado"
  "prio:P2|fbca04|Atrapalha, ha contorno"
  "prio:P3|c5def5|Detalhe ou melhoria menor"
  "area:backend|1d76db|Backend Java / Spring Boot"
  "area:frontend|0e8a16|Frontend React / TypeScript"
  "area:banco|0052cc|PostgreSQL, pgvector e migracoes Flyway"
  "area:infra|5319e7|Docker, CI/CD, seguranca e GCP"
  "area:docs|0075ca|README, ADRs, specs e guias"
  "risco:alto|b60205|Exige plano aprovado antes de codar"
  "bloqueada|000000|Depende de acao ou decisao externa"
  "precisa-spec|ededed|Escrever spec em docs/specs antes de implementar"
  "pr-grande-justificado|c2e0c6|PR acima de 800 linhas com justificativa no corpo"
)

for entry in "${labels[@]}"; do
  IFS='|' read -r nome cor desc <<< "$entry"
  gh label create "$nome" --color "$cor" --description "$desc" --force
done

echo "Labels padronizadas aplicadas com sucesso (${#labels[@]})."
