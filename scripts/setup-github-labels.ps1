# Cria ou atualiza de forma idempotente as labels padronizadas do repositorio via GitHub CLI.
# Pre-requisito: gh auth login com acesso ao repositorio.

$ErrorActionPreference = "Stop"

$labels = @(
    @{ Name = "tipo:bug"; Color = "d73a4a"; Desc = "Algo nao funciona como deveria" },
    @{ Name = "tipo:feature"; Color = "0e8a16"; Desc = "Funcionalidade nova" },
    @{ Name = "tipo:tecnica"; Color = "5319e7"; Desc = "Refatoracao, infra ou CI" },
    @{ Name = "tipo:docs"; Color = "0075ca"; Desc = "Documentacao" },
    @{ Name = "tipo:divida"; Color = "fbca04"; Desc = "Divida tecnica registrada" },
    @{ Name = "prio:P0"; Color = "b60205"; Desc = "Producao quebrada, dado em risco ou seguranca critica" },
    @{ Name = "prio:P1"; Color = "d93f0b"; Desc = "Fluxo importante bloqueado" },
    @{ Name = "prio:P2"; Color = "fbca04"; Desc = "Atrapalha, ha contorno" },
    @{ Name = "prio:P3"; Color = "c5def5"; Desc = "Detalhe ou melhoria menor" },
    @{ Name = "area:backend"; Color = "1d76db"; Desc = "Backend Java / Spring Boot" },
    @{ Name = "area:frontend"; Color = "0e8a16"; Desc = "Frontend React / TypeScript" },
    @{ Name = "area:banco"; Color = "0052cc"; Desc = "PostgreSQL, pgvector e migracoes Flyway" },
    @{ Name = "area:infra"; Color = "5319e7"; Desc = "Docker, CI/CD, seguranca e GCP" },
    @{ Name = "area:docs"; Color = "0075ca"; Desc = "README, ADRs, specs e guias" },
    @{ Name = "risco:alto"; Color = "b60205"; Desc = "Exige plano aprovado antes de codar" },
    @{ Name = "bloqueada"; Color = "000000"; Desc = "Depende de acao ou decisao externa" },
    @{ Name = "precisa-spec"; Color = "ededed"; Desc = "Escrever spec em docs/specs antes de implementar" },
    @{ Name = "pr-grande-justificado"; Color = "c2e0c6"; Desc = "PR acima de 800 linhas com justificativa no corpo" }
)

foreach ($l in $labels) {
    gh label create $l.Name --color $l.Color --description $l.Desc --force
}

Write-Output "Labels padronizadas aplicadas com sucesso ($($labels.Count))."
