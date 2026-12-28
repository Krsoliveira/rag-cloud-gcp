# RAG com tabelas e avaliação

O [ADR-0003](adr/0003-recuperacao-e-consultas-sobre-tabelas.md) registra a decisão e seus custos.

## Decisões

A busca híbrida existente combina similaridade vetorial e busca textual. O conteúdo recuperado continua sujeito ao isolamento por usuário. A segmentação mantém tabelas Markdown e repete o cabeçalho em fragmentos grandes.

Na geração de embeddings, cada linha de uma tabela simples recebe uma representação com os nomes das colunas. O trecho original permanece armazenado para citações. A indexação continua por trecho, sem um índice independente por linha.

- DOCX converte tabelas simples para Markdown.
- PDF nativo usa PDFBox por padrão. Para preservar a estrutura em PDFs complexos, configure um processador **Layout Parser** do Document AI em `GCP_DOCUMENT_AI_LAYOUT_PROCESSOR_ID`, na mesma região de `GCP_DOCUMENT_AI_LOCATION`. O serviço passa a enviar todos os PDFs ao processador, com custo e latência adicionais.
- O adaptador transforma blocos de tabelas do Layout Parser em Markdown, preservando cabeçalhos e a página inicial. Células mescladas ou linhas irregulares são sinalizadas para conferência. Tabelas entre páginas e cabeçalhos múltiplos exigem validação humana.
- O chat renderiza tabelas Markdown simples com cabeçalhos acessíveis. O conteúdo é escapado pelo React.
- Uma calculadora determinística atende perguntas explícitas sobre duas linhas de uma mesma tabela recuperada. Exemplo: “Qual foi o crescimento percentual de 2024 para 2025 na coluna Receita?”. Também aceita soma, média e diferença. Exige nomes exatos, unidades compatíveis e valores em formato brasileiro. A diferença é o segundo valor menos o primeiro. Crescimento exige base positiva. Se houver ambiguidade ou as linhas estiverem em trechos distintos, o cálculo é recusado.
- Outros formatos de pergunta seguem para o modelo. A calculadora não cobre agregações sobre todas as linhas nem valida a completude da tabela.

## Operação

1. Crie e autorize um processador Layout Parser no projeto e na região desejados. Consulte os [tipos de processador](https://cloud.google.com/document-ai/docs/processors-list).
2. Defina `GCP_DOCUMENT_AI_LAYOUT_PROCESSOR_ID` no ambiente do backend. Sem a variável, o comportamento anterior permanece ativo.
3. Reinicie o backend e reingira documentos de teste. Os trechos já indexados não são convertidos automaticamente. Preserve os originais antes de substituir qualquer documento.
4. Compare custo, latência e qualidade com uma amostra representativa. A integração com um processador real requer credenciais e recursos GCP válidos.

## Avaliação

O projeto já possui um Golden Set de integração em `GoldenSetRetrievalIntegrationTest`. Para comparar resultados exportados, use um conjunto de perguntas com documentos relevantes conhecidos. Registre os IDs recuperados em ordem de relevância e compare versões com o script `scripts/avaliar_recuperacao.py`. O script calcula Recall@k e MRR@k em nível de documento. Avalie separadamente a exatidão numérica, a fidelidade das citações e a recusa quando a evidência é insuficiente. Inclua PDFs digitalizados, tabelas com células mescladas, números negativos e perguntas sem resposta.

Exemplo de linha JSONL:

```json
{"pergunta":"Qual a receita de 2025?","relevantes":["doc-a"],"recuperados":["doc-b","doc-a"]}
```

Execute `python scripts/avaliar_recuperacao.py resultados.jsonl --k 5` na raiz do projeto. IDs repetidos são deduplicados na ordem da primeira ocorrência. Os exemplos são sintéticos e não representam resultados medidos do sistema.

## Referências consultadas

- [Google Cloud, Layout Parser](https://cloud.google.com/document-ai/docs/layout-parse-quickstart)
- [Google Cloud, resposta estruturada do Document AI](https://cloud.google.com/document-ai/docs/handle-response)
- [Google Cloud, avaliação de recuperação em RAG](https://cloud.google.com/blog/products/ai-machine-learning/optimizing-rag-retrieval)
- [Microsoft, estratégias de segmentação](https://learn.microsoft.com/azure/architecture/ai-ml/guide/rag/rag-chunking-phase)
- [mmRAG, benchmark de texto e tabelas](https://arxiv.org/abs/2505.11180), estudo de pesquisa que compara recuperação híbrida e reordenação.

A reordenação por modelo e consultas estruturadas em banco são possibilidades futuras. Avalie ganhos no conjunto de referência antes de acrescentar custo ou dependências.
