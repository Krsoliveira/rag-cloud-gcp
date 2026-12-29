<div align="center">

# RAG Cloud GCP

**Busca híbrida e conversas com fontes sobre seus documentos.**

[**Release v0.2.2**](https://github.com/Krsoliveira/rag-cloud-gcp/releases/tag/v0.2.2) · [Resultados do Golden Set](docs/validacao-qualidade.md#recuperação-e-tabelas)

![Demonstração do cadastro, biblioteca, chat com fontes e busca híbrida](docs/assets/demonstracao-rag-local.gif)

**Demonstração local** · Cadastro, biblioteca, chat com fontes e busca híbrida com dados fictícios.

### Resultados medidos

| Recuperação local | Recall@5 | MRR@5 | Latência p50 |
| --- | ---: | ---: | ---: |
| Lexical | 62,5% | 0,625 | 1,21 ms |
| Vetorial | 100% | 0,979 | 2,52 ms |
| Híbrida | 100% | 0,979 | 5,63 ms |

24 perguntas sobre oito documentos sintéticos, com embeddings locais. [Relatório de benchmarks](docs/benchmarks-rag.md) reúne gráficos, p95, resultados de tabelas, custo estimado e comandos de reprodução.

No [benchmark com Gemini real](docs/benchmark-gemini.md), 16/16 respostas tiveram fatos e citações esperados e 4/4 perguntas sem evidência foram recusadas. O p95 foi 3,69 s em uma amostra sintética pequena.

[![CI](https://github.com/Krsoliveira/rag-cloud-gcp/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/Krsoliveira/rag-cloud-gcp/actions/workflows/ci.yml?query=branch%3Amain)
[![DAST](https://github.com/Krsoliveira/rag-cloud-gcp/actions/workflows/dast.yml/badge.svg?branch=main)](https://github.com/Krsoliveira/rag-cloud-gcp/actions/workflows/dast.yml?query=branch%3Amain)
![Java](https://img.shields.io/badge/Java-21-ED8B00?style=flat-square&logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring_Boot-4.1-6DB33F?style=flat-square&logo=springboot&logoColor=white)
![React](https://img.shields.io/badge/React-TypeScript-61DAFB?style=flat-square&logo=react&logoColor=black)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL_17-pgvector-4169E1?style=flat-square&logo=postgresql&logoColor=white)
![Google Cloud](https://img.shields.io/badge/Google_Cloud-Vertex_AI-4285F4?style=flat-square&logo=googlecloud&logoColor=white)
[![License](https://img.shields.io/badge/license-MIT-green?style=flat-square)](LICENSE)

[Visão geral](#visão-geral) · [Execução local](#execução-local-e-testes) · [Arquitetura](#arquitetura) · [Demonstração](#demonstração-visual) · [Qualidade](#qualidade-ci-e-segurança)

</div>

## Visão geral

Plataforma **RAG (Retrieval-Augmented Generation)** multiusuário para organizar, buscar e conversar com documentos PDF, DOCX, TXT e Markdown. O backend Java 21 com Spring Boot segue arquitetura hexagonal. A interface usa React e TypeScript, com PostgreSQL 17 + pgvector e integrações Google Cloud.

O perfil local usa adaptadores determinísticos e permite experimentar o fluxo sem credenciais GCP. Recursos em nuvem e proteções de branch dependem da configuração do ambiente.

## Pré-requisitos

- **Java 21** (JDK LTS)
- **Node.js 20+** e npm
- **Maven** para executar o backend e os testes Java
- **Docker** (para PostgreSQL 17 + `pgvector` local e testes de integração com Testcontainers)
- **Conta Google Cloud** *(opcional — necessária apenas quando `APP_CLOUD_PROVIDER=gcp`)*

---

## Execução local e testes

1. Copie o template de ambiente na raiz do projeto:

   ```bash
   cp .env.example .env
   ```

   O Docker Compose lê `.env` automaticamente. O Maven usa as variáveis do processo ou os padrões do perfil `dev`; se alterar os valores locais do banco, exporte os mesmos valores antes de iniciar o backend. Não reutilize valores de desenvolvimento em produção.

2. Suba o PostgreSQL 17 com `pgvector`:

   ```bash
   docker compose up -d
   ```

3. Suba o backend (perfil `dev` ativado apenas via plugin local Maven):

   ```bash
   mvn -f backend/pom.xml spring-boot:run
   ```

   Health checks disponíveis em `http://localhost:8080/health`, `/health/liveness` e `/health/readiness`.

4. Execute formatação (Spotless), testes unitários, ArchUnit, integração real com Testcontainers (`pgvector/pgvector:pg17`, exige Docker ativo), JaCoCo e geração da SBOM CycloneDX:

   ```bash
   mvn -f backend/pom.xml clean verify
   ```

5. Frontend React + TypeScript (em outro terminal):

   ```bash
   cd frontend
   npm ci
   npm run dev        # http://localhost:5173 (proxy /api -> localhost:8080)
   npm run lint && npm run typecheck && npm run format:check && npm test && npm run build
   ```

A lista completa e documentada de variáveis está em [`.env.example`](.env.example).

Para usar o Gemini no GCP, configure `GCP_VERTEX_GEMINI_LOCATION` em uma localização compatível com o modelo. O exemplo usa `gemini-3.5-flash` em `us` e embeddings em `us-central1`. Revise residência e custos antes de ativar o provedor. Consulte o [guia de configuração do Gemini](docs/configuracao-gemini.md).

> **Aviso de segurança:** nunca versione `.env`, chaves `*.json` de Service Account ou segredos reais.

---

## Principais capacidades

- **Isolamento multiusuário:** autenticação JWT com hash seguro de senha e autorização por objeto (`usuario_id`) aplicada em toda consulta SQL, vetorial e de armazenamento.
- **Ingestão assíncrona idempotente:** validação de tipo por extensão, MIME e *magic bytes*, deduplicação por hash SHA-256, fila via Cloud Tasks e OCR condicional no Document AI.
- **Chunking estruturado:** segmentação que respeita fronteiras semânticas (seções, parágrafos, listas e tabelas) com metadados de página, seção e contagem de tokens.
- **Busca híbrida com `pgvector`:** combinação de similaridade vetorial (índice HNSW, métrica cosseno) com busca textual (`tsvector` em português) via *Reciprocal Rank Fusion* (RRF).
- **Embeddings versionados:** uso assimétrico de `RETRIEVAL_DOCUMENT` / `RETRIEVAL_QUERY` com dimensão e versão do modelo persistidas por chunk para reindexação segura.
- **Respostas fundamentadas:** Vertex AI (Google Gemini) devolvendo JSON estruturado com citações explícitas aos trechos recuperados e *policy gate* quando não há evidência suficiente.
- **Consultas a tabelas:** Markdown e DOCX preservam cabeçalhos. PDFs podem usar o Layout Parser do Document AI. O chat exibe tabelas e calcula operações explícitas entre duas linhas. Consulte [limites, configuração e avaliação](docs/rag-tabelas-e-avaliacao.md).
- **Execução desacoplada:** adaptadores locais/determinísticos (`APP_CLOUD_PROVIDER=local`) permitem rodar e testar tudo sem credenciais GCP reais.

---

---

## Arquitetura

![Arquitetura do RAG Cloud com os fluxos de ingestão e consulta](docs/assets/arquitetura-rag-v2.svg)

O frontend acessa a API REST autenticada do backend. A camada de domínio define as portas, enquanto os adaptadores conectam persistência, armazenamento, fila e serviços de IA. No GCP, Document AI apoia a extração de layout e OCR quando necessário, e Vertex AI fornece embeddings e geração.

Consulte a [arquitetura detalhada](docs/architecture.md), o [ADR-0001](docs/adr/0001-arquitetura-rag-hexagonal-pgvector-gcp.md) e o [guia da API](docs/api.md).

Para decisões e operação, consulte o [índice de ADRs](docs/adr/README.md), o [runbook](docs/runbook.md) e a [validação de qualidade](docs/validacao-qualidade.md).

## Demonstração visual

[Assistir à demonstração local de 2 min 15 s](docs/assets/demo-rag-cloud.mp4) · [Legendas em português](docs/assets/demo-rag-cloud-pt.vtt) · [Artigo técnico](docs/artigo-rag-cloud.md) · [Post para publicação](docs/post-tecnico.md)

O vídeo guiado, sem áudio, mostra a interface conectada ao backend local com dados sintéticos e adaptadores determinísticos.

O GIF no início do README mostra a aplicação com PostgreSQL, adaptadores locais determinísticos e um documento fictício. As capturas abaixo usam documentos fictícios e respostas simuladas da API.

### Chat com fontes

![Chat fundamentado com citações verificadas](docs/assets/demo-chat-citacoes-v2.png)

<details>
<summary>Ver documentos, busca híbrida e versão mobile</summary>

### Documentos e inspetor de chunks

![Documentos indexados e inspetor de chunks](docs/assets/demo-documentos-chunks-v2.png)

### Busca híbrida

![Busca híbrida com scores RRF, vetorial e lexical](docs/assets/demo-busca-hibrida-v2.png)

### Versão mobile

Interface em viewport móvel de 390 px, em tema claro, com a mesma conversa e citações da demonstração desktop.

<img src="docs/assets/demo-mobile-v2.png" alt="Conversa móvel sobre autenticação no Cloud Run, com resposta e duas citações" width="320" />

</details>

---

## Arquitetura em nuvem e cuidados com credenciais

- **Sem chaves estáticas em nuvem:** em Cloud Run (staging e produção), a autenticação com APIs Google Cloud usa *Application Default Credentials* (ADC) / *Workload Identity Federation*. O uso de arquivo JSON de Service Account (`GCP_CREDENTIALS_PATH`) é restrito ao desenvolvimento local e bloqueado pelo `.gitignore`.
- **Menor privilégio IAM:** cada integração (Storage, Document AI, Cloud Tasks e Vertex AI) requer apenas as permissões mínimas no recurso correspondente, sem papéis amplos de projeto.
- **Segredos validados no startup:** configurações obrigatórias falham rápido na inicialização (*fail fast*), sem valores padrão inseguros ou IDs de projeto embutidos no código.
- **Sem exposição de tokens ao navegador:** o cliente web autentica-se exclusivamente com a API do backend; tokens OAuth2 da Google Cloud nunca são enviados ao frontend.
- **Defesa contra *Indirect Prompt Injection* e XSS:** trechos recuperados de documentos são tratados como dado não confiável; o modelo responde em JSON validado por esquema e o frontend renderiza via componentes React sem `dangerouslySetInnerHTML`.
- **Privacidade:** logs estruturados com *correlation ID* não registram conteúdo de documentos, perguntas pessoais, senhas ou tokens.

---

---

## Qualidade, CI e segurança

O pipeline em `.github/workflows/` e a metodologia de issues/labels estão documentados no [`ADR-0002`](docs/adr/0002-fluxo-github-issues-e-ci-seguranca.md):

- **Qualidade e testes:** Spotless (Google Java Format), ArchUnit, JUnit 5 + Testcontainers (`pgvector/pgvector:pg17`) e catraca **JaCoCo** (`LINE >= 70%` em `domain.model` e `application.service`).
- **Segredos e SAST:** Gitleaks (`.gitleaks.toml`), Semgrep com relatório SARIF e CodeQL em repositório público.
- **Contêiner, dependências e SBOM:** Hadolint, Trivy (`fs`, `config` e `image`), Dependabot e SBOMs CycloneDX das aplicações e imagens. A release anexa os arquivos e o fluxo semanal verifica as SBOMs publicadas.
- **DAST:** OWASP ZAP Baseline e API Scan via OpenAPI em ambiente efêmero (`.github/workflows/dast.yml`, `.zap/rules.tsv`), com testes autenticados de isolamento.
- **Avaliação de recuperação:** Golden Set no backend e testes Python das métricas no job `avaliacao-rag`.

Consulte [qualidade e segurança](docs/qualidade-e-seguranca.md) para escopo, limitações e triagem.
- **Higiene do PR:** Conventional Commits, tamanho alvo de até ~400 linhas (bloqueio acima de 800 sem exceção) e bloqueio de edição/exclusão de migrações Flyway existentes.
- **Issues e labels:** scripts idempotentes em [`scripts/setup-github-labels.ps1`](scripts/setup-github-labels.ps1) e [`scripts/setup-github-labels.sh`](scripts/setup-github-labels.sh).

---

## Estrutura do repositório

```text
rag-cloud-gcp/
├── backend/                   # API Spring Boot (Java 21, Maven, arquitetura hexagonal)
├── frontend/                  # SPA React + TypeScript (Vite)
├── docs/
│   ├── architecture.md        # Visão técnica, portas, fluxos e ambientes
│   └── adr/                   # Registros de decisão arquitetural
├── .github/                   # Templates de issue/PR, CODEOWNERS, Dependabot e CI
├── .editorconfig
├── .env.example
├── .gitignore
├── CONTRIBUTING.md
├── LICENSE
└── README.md
```

---

---

## Roadmap

- [x] **Fase 1:** Fundação do repositório, documentação de arquitetura, ADR-0001, templates GitHub e licença MIT
- [x] **Fase 2A:** Docker Compose (`pgvector/pgvector:pg17`), esqueleto hexagonal Java 21 + Spring Boot 4.1, Flyway V1, `/health`, RFC 9457, logs JSON, ArchUnit e Testcontainers
- [x] **CI e segurança:** Workflows GitHub Actions fixados por SHA (Gitleaks, Semgrep, CodeQL, Trivy, Hadolint, SBOM, OWASP ZAP DAST, JaCoCo, higiene de PR e ADR-0002)
- [x] **Fase 2B:** Autenticação JWT multiusuário, isolamento por objeto (`usuario_id`), CORS restrito, cabeçalhos de segurança e *rate limiting*
- [x] **Fase 2C:** Pipeline de ingestão assíncrona, chunking estruturado, embeddings versionados, busca híbrida RRF, adaptadores GCP e *golden set* de avaliação offline
- [x] **Fase 2D:** Frontend React + TypeScript, CI rígido (build, lint, testes, Gitleaks, Semgrep/CodeQL, Trivy, SBOM) e capturas/GIF de demonstração

---

---

## Contribuição

Consulte [`CONTRIBUTING.md`](CONTRIBUTING.md) para o fluxo de branches, padrão de commits, tamanho de PRs e definição de pronto.

---

## Licença

Distribuído sob a licença **MIT**. Veja [`LICENSE`](LICENSE) para mais detalhes.

---

## Autor

**Kaique Rafael dos Santos Oliveira**

[![LinkedIn](https://img.shields.io/badge/LinkedIn-Kaique_Rafael-0A66C2?style=flat-square&logo=linkedin)](https://www.linkedin.com/in/kaique-rafael-oliveira-858294166/)
[![GitHub](https://img.shields.io/badge/GitHub-Krsoliveira-181717?style=flat-square&logo=github)](https://github.com/Krsoliveira)

Consulte a [validação de qualidade e staging](docs/validacao-qualidade.md) para os experimentos e verificações de release.
