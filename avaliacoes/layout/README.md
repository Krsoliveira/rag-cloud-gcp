# Benchmark de tabelas em PDF

O conjunto [versionado](casos.json) contém cinco PDFs pesquisáveis, totalizando seis páginas. Os casos cobrem tabelas de duas a quatro colunas, cabeçalhos repetidos em páginas distintas, rótulos compostos, números negativos e decimais. Todos os valores são fictícios.

## Método

- **PDFBox local** usa o extrator atual e o adaptador local de OCR. Foram realizadas dez medições por PDF após um aquecimento descartado.
- **Document AI Layout Parser** usa o adaptador do backend, incluindo o fatiamento, a requisição síncrona e a conversão dos blocos em Markdown. São três medições por PDF.
- Cada medição vai do início da extração à obtenção dos blocos e exclui leitura do arquivo, indexação e consulta. A primeira extração de cada PDF segue para a ingestão, sem nova chamada à API.
- A precisão e o recall de linhas comparam as células em ordem, ignorando caixa e diferenças de espaço. O cálculo exige linhas tabulares estruturadas. O recall penaliza cabeçalhos ausentes e o denominador de precisão fica indefinido se o extrator não produzir linhas estruturadas.
- Cada método indexa o mesmo corpus em uma conta sintética separada, usando PostgreSQL com pgvector, embeddings locais e busca híbrida RRF. Conta-se o primeiro chunk entre os cinco que cobre a página de referência do documento. A calculadora do backend avalia a resposta numérica com esses candidatos.
- O custo de API é estimado pelo número de páginas processadas e pela [tarifa pública do Document AI](https://cloud.google.com/products/document-ai/pricing). Inferência, armazenamento e a infraestrutura local ficam fora dessa estimativa.

## Resultados de 28/12/2026

Testamos o Layout Parser `pretrained-layout-parser-v3.5-2026-07-09` na localização `us`. Os [registros por PDF](resultados/2026-12-28.jsonl) e o [resumo calculado](resultados/2026-12-28-resumo.json) preservam as medições individuais.

| Indicador | PDFBox local | Document AI Layout Parser |
| --- | ---: | ---: |
| Linhas estruturadas corretas | 0 de 19 | 19 de 19 |
| Precisão de linhas estruturadas | Indefinida, sem linhas emitidas | 100% |
| Recall de linhas estruturadas | 0% | 100% |
| Página esperada no top 5 | 5 de 5 | 5 de 5 |
| MRR da página no top 5 | 1,00 | 1,00 |
| Respostas numéricas corretas | 0 de 5, todas recusadas | 5 de 5 |
| Latência mediana por PDF | 11,2 ms | 6,68 s |
| Latência p95 por PDF | 39,4 ms | 12,75 s |
| Chamadas medidas | 50 extrações locais | 15 requisições de API |
| Custo estimado de API | US$ 0,00 | US$ 0,18 por 18 páginas |

Neste conjunto, os dois métodos localizaram a evidência. A estrutura preservada pelo Layout Parser permitiu responder às perguntas de soma e crescimento sem inferir colunas de texto corrido. A precisão e o recall usam a primeira extração de cada PDF. Os tempos refletem a máquina e a conexão usadas na execução. O p95 usa o percentil empírico de amostras pequenas. O custo vem da tarifa pública por página, sem consulta à fatura.

## Reprodução

Com Java 21, Python e Docker disponíveis, execute na raiz do repositório.

```bash
python scripts/benchmark_layout.py gerar backend/target/layout-pdfs
mvn -B -f backend/pom.xml -Dtest=LayoutBenchmark -Dbenchmark.layout=true test
```

O comando roda o baseline local. Para incluir a chamada faturável, configure ADC no ambiente de execução, um processador Layout Parser ativo na localização `us` e as variáveis `BENCHMARK_GCP_PROJECT` e `BENCHMARK_LAYOUT_PROCESSOR`. Autorize o custo da execução antes de ativar o modo cloud.

```bash
mvn -B -f backend/pom.xml -Dtest=LayoutBenchmark -Dbenchmark.layout=true -Dbenchmark.layout.cloud=true test
python scripts/benchmark_layout.py comparar backend/target/layout-resultados.jsonl
```

O programa limita a rodada a nove páginas e faz três rodadas no modo cloud. A US$ 0,01 por página, o conjunto atual custa aproximadamente US$ 0,18 em uma execução sem retries. Três tentativas para todas as chamadas desse conjunto chegariam a US$ 0,54. A comparação lê um registro de cada método por PDF, com os tempos individuais preservados.

## Habilitação e fallback

Recomenda-se manter o Layout Parser opcional e selecioná-lo para acervos que precisam responder perguntas numéricas sobre tabelas. A decisão deve considerar um orçamento por página, o prazo de ingestão e o desempenho em uma amostra representativa. Use o perfil GCP com `GCP_DOCUMENT_AI_LAYOUT_PROCESSOR_ID` preenchido para ativá-lo. Com esse campo vazio, PDFs com camada textual suficiente seguem para PDFBox. PDFs com baixa densidade textual seguem para o OCR padrão no perfil GCP. O código atual sinaliza falha de processamento se o Layout Parser falhar ou devolver zero blocos utilizáveis. Voltar para o caminho padrão exige retirar a configuração do Layout Parser e reprocessar os documentos afetados.

Tabelas com células mescladas ou irregulares podem virar texto com indicação para conferir o original. Priorize preservar as fontes e manter a recusa para cálculos que dependam de uma tabela ambígua. Antes de habilitar por padrão, amplie a amostra com scans, células mescladas, layouts sem bordas e PDFs mais longos.
