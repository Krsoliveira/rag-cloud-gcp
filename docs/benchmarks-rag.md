# Benchmarks de qualidade e eficiência

Este relatório reúne medições locais e validações pontuais em GCP. Os resultados descrevem os conjuntos e ambientes indicados. A eficiência de produção depende do corpus, dos modelos e da carga.

## Recuperação local

Em 29/12/2026, com Java 21, PostgreSQL 17.12 e pgvector em Docker no Windows, foram indexados oito documentos Markdown sintéticos. O conjunto contém 24 perguntas com um documento relevante conhecido por pergunta. O adaptador de embeddings local usa hashing determinístico de tokens.

![Recall e MRR das três estratégias](assets/benchmark-buscas.svg)

| Estratégia | Recall@5 | MRR@5 | p50 | p95 |
| --- | ---: | ---: | ---: | ---: |
| Lexical | 62,5% | 0,625 | 1,21 ms | 2,28 ms |
| Vetorial | 100% | 0,979 | 2,52 ms | 4,91 ms |
| Híbrida com RRF | 100% | 0,979 | 5,63 ms | 53,46 ms |

Cada estratégia recebeu uma rodada de aquecimento por pergunta e três medições, totalizando 72 medições por estratégia. O tempo inclui a consulta ao banco e, quando aplicável, a geração local do embedding. O caminho híbrido usa o serviço da aplicação. As consultas lexical e vetorial isoladas usam SQL de avaliação equivalente aos componentes da busca híbrida. A medição inclui a comunicação JDBC com o banco no contêiner.

O Recall@5 calcula a fração de documentos relevantes recuperados. O MRR@5 considera a posição do primeiro documento relevante. Os resultados são limitados a cinco chunks e deduplicados por documento para calcular as métricas. O p50 usa a mediana e o p95 usa o percentil empírico por posição mais próxima. Consulte as [medições individuais](../avaliacoes/buscas/2026-12-29.jsonl) e o [resumo](../avaliacoes/buscas/2026-12-29-resumo.json).

Neste conjunto, a busca híbrida e a vetorial tiveram a mesma qualidade observada. A busca híbrida teve maior latência, especialmente no p95. O conjunto pequeno, as perguntas com termos compartilhados e os embeddings locais limitam a generalização. Os tempos podem variar com máquina, Docker e carga. A comparação não mede a geração de respostas com Gemini nem o custo de inferência em produção.

### Reprodução

Com Java 21, Maven, Python 3 e Docker ativos, execute na raiz:

```bash
mvn -B -f backend/pom.xml -Dtest=ComparacaoBuscasIntegrationTest test
python3 scripts/resumir_benchmark_buscas.py backend/target/comparacao-buscas.jsonl --k 5
python3 -B -m unittest discover -s scripts -p 'test_*.py'
```

O job de backend da CI executa o teste e publica o artefato `benchmark-buscas` com as medições e o resumo. Os valores de latência de uma nova execução serão diferentes.

## Tabelas e PDFs

O [benchmark de layout](../avaliacoes/layout/README.md) avaliou cinco PDFs sintéticos. O Layout Parser recuperou 19 de 19 linhas estruturadas e respondeu corretamente a cinco de cinco perguntas numéricas. O PDFBox local localizou as páginas esperadas e recusou os cinco cálculos por falta de linhas estruturadas. As medianas de extração foram 11,2 ms para PDFBox e 6,68 s para Layout Parser.

O custo estimado da API foi US$ 0,18 para 18 páginas processadas nas 15 requisições medidas. A estimativa usa a tarifa por página e exclui infraestrutura, armazenamento e inferência. O benchmark não consulta a fatura.

## Ingestão e segurança

- A [validação de staging](staging-cloud-tasks-oidc.md) registrou uma ingestão real com Cloud Tasks e OIDC. O documento sintético foi confirmado como indexado cerca de 3,7 s após o upload. Uma única execução não estabelece uma distribuição de latência.
- Os [testes de segurança do RAG](validacao-qualidade.md#segurança-do-rag) cobrem isolamento por usuário, validação de citações e recusa sem evidência. A geração é controlada nos testes de integração.
- Os [controles de CI e segurança](qualidade-e-seguranca.md) incluem testes, SAST, DAST e SBOM.

## Próximas medições

O [benchmark de respostas com Gemini](benchmark-gemini.md) mediu fidelidade aproximada, recusas, latência e custo estimado em 20 consultas sintéticas com modelos reais. Para ampliar a evidência, inclua perguntas revisadas, documentos de formatos variados e concorrência representativa. Qualquer execução faturável em GCP exige autorização específica.
