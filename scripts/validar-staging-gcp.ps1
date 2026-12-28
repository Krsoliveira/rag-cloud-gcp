[CmdletBinding()]
param(
    [string]$Project = "meu-rag-java-2026",
    [Parameter(Mandatory)][string]$Region,
    [Parameter(Mandatory)][string]$Queue,
    [Parameter(Mandatory)][string]$Service,
    [Parameter(Mandatory)][string]$ServiceAccount
)

$ErrorActionPreference = "Stop"
if (-not (Get-Command gcloud -ErrorAction SilentlyContinue)) {
    throw "gcloud não está disponível no PATH. Instale o Google Cloud CLI e autentique o ADC."
}
if ($Project -notmatch '^[a-z][a-z0-9-]{4,28}[a-z0-9]$') {
    throw "ID de projeto inválido."
}

function Testar-ComandoGcp {
    param([string]$Nome, [string[]]$Argumentos)
    & gcloud @Argumentos --quiet 2>$null | Out-Null
    if ($LASTEXITCODE -ne 0) {
        throw "Falha na verificação $Nome. Confira acesso e configuração no GCP."
    }
    Write-Output "$Nome confirmado."
}

# O token fica apenas no pipeline e é descartado.
Testar-ComandoGcp "ADC" @("auth", "application-default", "print-access-token")
Testar-ComandoGcp "Projeto" @("projects", "describe", $Project, "--format=value(projectId)")
Testar-ComandoGcp "Cloud Run" @("run", "services", "describe", $Service, "--region=$Region", "--project=$Project", "--format=value(metadata.name)")
Testar-ComandoGcp "Cloud Tasks" @("tasks", "queues", "describe", $Queue, "--location=$Region", "--project=$Project", "--format=value(name)")
Testar-ComandoGcp "Conta de serviço" @("iam", "service-accounts", "describe", $ServiceAccount, "--project=$Project", "--format=value(email)")
Write-Output "Verificações somente leitura concluídas. Valide uma tarefa real conforme o runbook."
