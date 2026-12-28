# ADR-0001: Arquitetura RAG Hexagonal com PostgreSQL/pgvector e Google Cloud

- **Status:** Implementado (decisão original proposta em 2026-12-20)
- **Data:** 2026-12-20
- **Decisores:** Kaique Rafael dos Santos Oliveira

## Contexto

O projeto `rag-cloud-gcp` tem como objetivo demonstrar engenharia de software e arquitetura em nuvem em um sistema RAG multiusuário completo, seguro e reproduzível. Os requisitos principais são:

1. Controle total sobre estratégia de **chunking**, metadados, **embeddings** (modelo, dimensão e versionamento) e algoritmo de **recuperação híbrida**.
2. Consistência transacional entre metadados de usuário/documento e vetores indexados, com isolamento estrito por `usuario_id`.
3. Execução local simples e testes de integração reais no CI sem depender de credenciais pagas na nuvem.
4. Integração real com serviços gerenciados do Google Cloud (Cloud Storage, Document AI, Cloud Tasks e Vertex AI) em staging e produção.
5. Alinhamento com a stack principal adotada: Java 21 (Spring Boot) e React + TypeScript.

## Alternativas avaliadas

### Opção 1 — Vertex AI Agent Builder / Discovery Engine puro
- **Prós:** menos código inicial de indexação e busca; serviço totalmente gerenciado.
- **Contras:** abstrai (*caixa-preta*) chunking, metadados finos, embeddings e fusão híbrida; dificulta testes de integração determinísticos no CI e encarece validação local sem nuvem.

### Opção 2 — Banco vetorial dedicado (Qdrant) + PostgreSQL para metadados
- **Prós:** recursos especializados de busca vetorial e filtragem de alta escala.
- **Contras:** dois bancos para operar, fazer backup, versionar e manter sincronizados em operações de atualização e exclusão (risco de inconsistência entre documento e chunks).

### Opção 3 — Java 21 (Spring Boot, hexagonal) + React/TS + PostgreSQL 17 (`pgvector`) + GCP atrás de portas *(Escolhida)*
- **Prós:**
  - Transações ACID únicas cobrindo `documentos`, `documento_chunks` e `usuarios`.
  - Busca híbrida nativa (HNSW vetorial + `tsvector` GIN + RRF) em um único banco.
  - Testes de integração reais e baratos com Testcontainers (`pgvector/pgvector:pg17`).
  - Controle explícito de chunking, versionamento de embeddings e avaliação offline (*golden set*).
  - Portas de domínio isolam GCS, Document AI, Cloud Tasks e Vertex AI, permitindo perfil `local` sem credenciais.
- **Contras:**
  - Em escalas muito altas (dezenas/centenas de milhões de vetores), índices HNSW em PostgreSQL exigem dimensionamento cuidadoso de RAM e tuning de *iterative scan*.
  - Maior código inicial do que um serviço gerenciado caixa-preta (mitigado por estrutura enxuta e testes ArchUnit).

## Decisão

Adotar a **Opção 3**:

- Backend em **Java 21 + Spring Boot** com arquitetura hexagonal (`io.github.krsoliveira.rag.{domain,application,infrastructure}`).
- Banco relacional e vetorial unificado em **PostgreSQL 17 + `pgvector`** com migrações versionadas via **Flyway**.
- Frontend em **React + TypeScript** (Vite).
- Serviços **Google Cloud** (GCS, Document AI, Cloud Tasks, Vertex AI Embeddings e Gemini) encapsulados atrás de portas no domínio, com adaptadores `local` para desenvolvimento e demonstração.
- Multiusuário com JWT e isolamento obrigatório por `usuario_id` em todas as camadas.

## Consequências

- **Positivas:** portfólio mais forte em engenharia de RAG (chunks, embeddings, busca híbrida, avaliação), CI confiável com banco vetorial real, menor custo operacional inicial e facilidade para trocar provedores de nuvem ou modelos no futuro.
- **Negativas / Trade-offs:** necessidade de gerenciar migrações de dimensão de embedding (estratégia expandir → reindexar → trocar → contrair), tuning de índices HNSW/GIN e atenção ao pré-filtro vs. pós-filtro em consultas multiusuário.
- **Gatilho de revisão:** reavaliar banco vetorial dedicado caso o volume ultrapasse a capacidade confortável de memória do PostgreSQL para HNSW ou a latência p95 de busca degrade além do alvo após tuning.
