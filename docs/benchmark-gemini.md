# Benchmark de respostas com Gemini

Em 29/12/2026, o serviço de chat foi avaliado com geração real do Gemini 3.5 Flash no endpoint multirregional `us` e embeddings `gemini-embedding-001` em `us-central1`. PostgreSQL/pgvector rodou em Testcontainers local. O conjunto contém quatro documentos sintéticos e dez perguntas, incluindo duas sem resposta. Cada pergunta foi executada duas vezes.

## Resultados

| Indicador | Resultado |
| --- | ---: |
| Fatos esperados e citação correta | 16/16 |
| Recusas corretas | 4/4 |
| Latência p50 | 3,01 s |
| Latência p95 | 3,69 s |
| Custo estimado das 20 consultas | US$ 0,1061 |
| Custo médio estimado por consulta | US$ 0,00531 |

Consulte as [respostas e medições](../avaliacoes/gemini/2026-12-29.jsonl) e o [resumo reproduzível](../avaliacoes/gemini/2026-12-29-resumo.json). A revisão das respostas sintéticas não identificou afirmações adicionais sem suporte. A amostra pequena, as repetições e a ausência de carga concorrente limitam a generalização.

## Método e limites

- A latência abrange a chamada ao serviço de chat, incluindo recuperação, geração quando acionada e persistência das mensagens. A ingestão inicial fica fora dessa medida. O p50 usa a mediana e o p95 usa a posição empírica mais próxima.
- A avaliação confere fatos esperados por correspondência textual normalizada e a origem das citações validadas pelo chat. Esses indicadores aproximam a fidelidade. Afirmações adicionais precisam de revisão humana.
- A recusa é correta quando uma pergunta sem resposta não recebe evidência nem fontes.
- Os tokens de geração vêm de `usageMetadata`, incluindo saída e raciocínio. Foram registrados 11.348 tokens de entrada e 8.809 de saída e raciocínio. O custo usa US$ 1,65 e US$ 9,90 por milhão de tokens, respectivamente. Os embeddings usam uma estimativa conservadora por bytes UTF-8 a US$ 0,15 por milhão. Consulte os [preços](https://cloud.google.com/model-garden/pricing) e a [documentação de endpoints](https://docs.cloud.google.com/gemini/platform/resources/locations) antes de repetir.
- O valor é uma estimativa das consultas medidas. Exclui ingestão, impostos, infraestrutura e possíveis tentativas adicionais. A fatura é a fonte do valor efetivamente cobrado.
- A tentativa anterior com `gemini-2.5-flash` em `us-central1` retornou HTTP 404. O [ciclo de vida publicado pelo Google](https://docs.cloud.google.com/gemini/platform/models/model-versions) informa aposentadoria em 20/10/2026. Consulte a [configuração atual](configuracao-gemini.md) e a [issue #45](https://github.com/Krsoliveira/rag-cloud-gcp/issues/45).

## Execução autorizada

Requer Java 21, Maven, Python, Docker, ADC e acesso ao Vertex AI. Confirme preços, localização e orçamento antes de executar. A CI normal mantém o teste desabilitado. A execução pode gerar cobranças.

```bash
PROJETO=ID_DO_PROJETO_AUTORIZADO
mvn -B -f backend/pom.xml -Dtest=BenchmarkGeminiIntegrationTest \
  -Dbenchmark.gemini=true -Dbenchmark.gemini.authorized=true \
  -Dbenchmark.gemini.project="$PROJETO" -Dbenchmark.gemini.authorizedProject="$PROJETO" \
  -Dbenchmark.gemini.budget=2 \
  -Dbenchmark.gemini.authorizedLocation=us test
python3 scripts/resumir_benchmark_gemini.py backend/target/benchmark-gemini.jsonl
```

O JSONL contém perguntas, respostas sintéticas, fontes, tempos e uso de tokens. Revise o conteúdo antes de publicá-lo. A reserva operacional considera três tentativas por chamada, limite de 1536 tokens de saída e uma margem para o teste inicial. O teste interrompe novas chamadas ao atingir a reserva ou o prazo. A reserva não controla outros usos do projeto. O teste não cria serviços Cloud Run, bancos ou filas no GCP. Não repita a execução sem revisar o orçamento acumulado.
