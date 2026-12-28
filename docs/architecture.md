# Arquitetura — rag-cloud-gcp

Este documento descreve a arquitetura alvo da plataforma **rag-cloud-gcp**. A justificativa das escolhas principais está registrada no [`ADR-0001`](adr/0001-arquitetura-rag-hexagonal-pgvector-gcp.md).

## 1. Visão geral e camadas

O backend em Java 21 + Spring Boot segue **arquitetura hexagonal** (pacote base `io.github.krsoliveira.rag`), garantindo que regras de negócio e de pipeline RAG possam ser testadas sem depender de framework, banco ou APIs externas:

| Camada | Pacote | Responsabilidade |
|---|---|---|
| Domínio | `domain/` | Entidades, objetos de valor, invariantes, exceções de domínio e **portas** (interfaces). Sem dependências de Spring, JPA ou SDKs GCP. |
| Aplicação | `application/` | Casos de uso de ingestão, busca híbrida, conversa e autenticação. Orquestram as portas do domínio. |
| Infraestrutura | `infrastructure/` | Adaptadores HTTP (`/api/v1`), segurança JWT, persistência PostgreSQL/`pgvector`, migrações Flyway, adaptadores GCP e adaptadores locais (`local`). |

**Direção obrigatória de dependência:** `infrastructure` → `application` → `domain`. Essa regra será verificada automaticamente por testes ArchUnit no CI.

O frontend em React + TypeScript organiza-se em `src/components/`, `src/hooks/`, `src/services/` (cliente HTTP tipado da API) e `src/test/`.

## 2. Portas de integração

Todas as integrações com nuvem e armazenamento vetorial ficam atrás de portas do domínio, permitindo alternar entre `APP_CLOUD_PROVIDER=gcp` e `APP_CLOUD_PROVIDER=local` sem alterar casos de uso:

| Porta | Adaptador `gcp` | Adaptador `local` |
|---|---|---|
| `DocumentoStoragePort` | Google Cloud Storage (prefixo por `usuario_id`) | Sistema de arquivos local isolado (`data/local-storage/`) |
| `OcrPort` | Google Document AI (lotes de até 15 páginas; Layout Parser opcional) | Adaptador local sem OCR externo |
| `FilaIngestaoPort` | Google Cloud Tasks (OIDC validado no worker; chave de idempotência no pedido) | Executor assíncrono local idempotente |
| `EmbeddingPort` | Vertex AI Embeddings (`gemini-embedding-001`) | Gerador vetorial determinístico para testes e demo |
| `VectorStorePort` | PostgreSQL 17 + `pgvector` (HNSW + `tsvector` + RRF) | Mesmo adaptador PostgreSQL 17 + `pgvector` (Docker/Testcontainers) |
| `GeradorRespostaPort` | Vertex AI (Google Gemini) com saída JSON validada | Gerador estruturado local para modo demo |

## 3. Fluxo de ingestão assíncrona

1. **Upload autenticado (`POST /api/v1/documentos`):** valida JWT, tamanho máximo (50 MB), extensão, tipo MIME e *magic bytes*, além de sanitizar o nome original do arquivo.
2. **Deduplicação:** calcula hash SHA-256 no escopo do `usuario_id`; duplicatas não geram reprocessamento desnecessário.
3. **Armazenamento e registro:** persiste o binário no `DocumentoStoragePort` e cria o registro `documentos` com status `AGUARDANDO` no PostgreSQL.
4. **Enfileiramento:** despacha tarefa via `FilaIngestaoPort` com chave baseada em documento e versão. O processamento verifica se a versão já foi indexada antes de repetir o trabalho.
5. **Extração e OCR condicional:** verifica se o PDF possui texto nativo extraível (heurística nas primeiras páginas); PDFs escaneados usam `OcrPort`. Quando configurado, o Layout Parser recebe todos os PDFs. DOCX e TXT/Markdown são extraídos diretamente.
6. **Chunking estruturado:** segmenta o conteúdo preservando fronteiras lógicas (títulos, parágrafos, listas e tabelas), respeitando janela e *overlap* configuráveis (`RAG_CHUNK_MAX_TOKENS`, `RAG_CHUNK_OVERLAP_TOKENS`) e gravando metadados (`documento_id`, `usuario_id`, `chunk_index`, `pagina_inicio`, `pagina_fim`, `secao`, `conteudo_hash`, `token_count`).
7. **Embeddings em lote:** chama `EmbeddingPort` com `task_type=RETRIEVAL_DOCUMENT`, dimensão configurada (`GCP_VERTEX_EMBEDDING_DIM`) e grava `embedding_model_version` em cada chunk. Erros transitórios (429/503) usam *backoff* exponencial e *retry* da fila; erros irrecuperáveis marcam o documento como `ERRO`.
8. **Persistência transacional:** substitui atomicamente os chunks da versão anterior no PostgreSQL + `pgvector` e atualiza o status para `INDEXADO`.

## 4. Fluxo de consulta híbrida e grounding

1. **Entrada autenticada:** o servidor extrai `usuario_id` exclusivamente do token JWT (nunca de campo enviado pelo cliente) e aceita categoria e quantidade máxima de resultados opcionais.
2. **Embedding da pergunta:** gera o vetor de consulta via `EmbeddingPort` com `task_type=RETRIEVAL_QUERY`.
3. **Recuperação híbrida (`pgvector`):** executa em PostgreSQL:
   - busca vetorial por distância de cosseno (`<=>`) com índice **HNSW**;
   - busca lexical via `tsvector` / `websearch_to_tsquery` em português com índice **GIN**;
   - fusão de rankings por **Reciprocal Rank Fusion (RRF)** (`k = RAG_HYBRID_RRF_K`), sempre filtrando por `usuario_id`.
4. **Policy gate:** se não houver evidência mínima (conjunto vazio ou abaixo do limiar configurado), retorna resposta transparente de ausência de evidência sem acionar o LLM.
5. **Geração estruturada:** envia ao `GeradorRespostaPort` instruções de sistema fixas + trechos delimitados como dado não confiável. O modelo retorna JSON estruturado (`resposta`, `evidenciaSuficiente`, `citacoes[]` referenciando `chunkId`s reais). O serviço confere os trechos citados contra o conteúdo recuperado. Perguntas explícitas compatíveis sobre duas linhas de uma tabela podem ser resolvidas pela calculadora determinística.
6. **Renderização segura:** o frontend exibe o texto e os cartões de citação com componentes React (zero `dangerouslySetInnerHTML`).

## 5. Ambientes e deploy

| Ambiente | Origem | Infraestrutura alvo | Observações |
|---|---|---|---|
| `local` | Workstation | Docker Compose (`pgvector/pgvector:pg17`) + backend/frontend locais | `APP_CLOUD_PROVIDER=local` por padrão |
| `staging` | Branch `develop` | Cloud Run + PostgreSQL gerenciado com `pgvector` | Banco, bucket, fila e segredos isolados; ADC/WIF |
| `producao` | Branch `main` | Cloud Run + PostgreSQL gerenciado com `pgvector` | Segredos próprios, promoção via release `develop` → `main` |

## 6. Segurança, observabilidade e privacidade

- **Erros HTTP:** padronizados em Problem Details (RFC 9457), sem vazar *stack traces* ou detalhes internos.
- **Saúde:** endpoints de *liveness* e *readiness* separados via Spring Boot Actuator (`/health`).
- **Logs:** JSON estruturado com *correlation ID* propagado entre API e worker de ingestão; proibido registrar senhas, tokens, conteúdo de documentos ou perguntas pessoais.
- **Autorização e LGPD:** cada documento, chunk, conversa e blob pertence a um `usuario_id`. Exclusão de documento remove registro, chunks e blob correspondente. Regras de retenção e conformidade legal requerem revisão humana antes de operação com usuários reais.

## 7. Limites e operação

O [guia de tabelas e avaliação](rag-tabelas-e-avaliacao.md) descreve o Layout Parser opcional, as operações numéricas suportadas e a avaliação da recuperação. Consulte o [runbook](runbook.md) para diagnóstico e recuperação e o [guia de qualidade e segurança](qualidade-e-seguranca.md) para a cobertura das verificações.
