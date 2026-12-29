# Construindo um RAG documental com respostas verificáveis

Como transformar documentos em uma base consultável e mostrar de onde veio cada resposta? No RAG Cloud GCP, o objetivo foi construir um fluxo documental completo, com isolamento por usuário, recuperação híbrida e evidências que podem ser inspecionadas.

## Do arquivo à resposta

O backend recebe arquivos PDF, DOCX, TXT e Markdown, valida o formato e registra o documento. A ingestão extrai o conteúdo, separa trechos preservando a estrutura disponível e grava os vetores no PostgreSQL com pgvector. Cada trecho mantém metadados como seção, página e versão do modelo de embeddings.

Na consulta, a busca vetorial encontra trechos semanticamente próximos e a busca textual procura termos em português. O Reciprocal Rank Fusion combina as posições dos dois rankings. O serviço verifica se há evidência suficiente antes da geração e valida as citações contra os trechos recuperados. A interface apresenta as fontes junto à resposta.

O [diagrama de arquitetura](assets/arquitetura-rag-v2.svg) mostra as duas etapas. A [demonstração local](assets/demo-rag-cloud.mp4) percorre cadastro, ingestão, inspeção de trechos e consulta com dados sintéticos.

## Decisões de engenharia

O backend Java e Spring Boot usa portas para separar os casos de uso dos adaptadores. Isso permite executar o projeto com PostgreSQL e adaptadores locais determinísticos, além de configurar integrações com Cloud Storage, Cloud Tasks, Document AI e Vertex AI no GCP. O perfil local facilita a reprodução sem credenciais de nuvem. A qualidade dos embeddings locais difere da obtida com o modelo real.

O isolamento por usuário é aplicado na recuperação e no acesso aos documentos. O contexto enviado ao modelo é delimitado como conteúdo não confiável e as citações são verificadas. Esses controles reduzem riscos específicos, mas exigem avaliação contínua contra instruções maliciosas em documentos.

Para PDFs com tabelas, o texto extraído pode perder a relação entre células. O Layout Parser opcional preserva mais estrutura no conjunto avaliado. Perguntas numéricas compatíveis sobre duas linhas podem usar uma calculadora determinística. Tabelas complexas ainda precisam de revisão.

## O que foi medido

No [benchmark de recuperação](benchmarks-rag.md), 24 perguntas sobre oito documentos sintéticos produziram Recall@5 de 100% para a busca híbrida e a vetorial, e 62,5% para a lexical. A busca híbrida teve p50 de 5,63 ms e p95 de 53,46 ms no ambiente local medido. O conjunto usa embeddings locais e não representa toda a diversidade de documentos.

O [benchmark com Gemini](benchmark-gemini.md) avaliou 20 consultas, com duas execuções de cada uma das dez perguntas. As 16 respostas esperadas tiveram fatos e citações corretos, e as quatro perguntas sem resposta foram recusadas. A latência p95 foi de 3,69 s e o custo estimado das consultas foi US$ 0,1061. A estimativa exclui ingestão e infraestrutura e não substitui a fatura.

A [validação de staging](staging-cloud-tasks-oidc.md) registrou uma ingestão real com Cloud Tasks e OIDC. O documento sintético ficou indexado em cerca de 3,7 s após o upload. Uma execução confirma o fluxo observado e oferece pouca informação sobre o comportamento sob carga.

## Como explorar

O [README](../README.md) descreve a execução local e reúne as capturas da interface. Os [ADRs](adr/README.md) registram as decisões de arquitetura. Os workflows do repositório executam testes, verificações SAST e DAST e geração de SBOMs.

Uma próxima etapa para uso em produção seria ampliar o conjunto de avaliação, testar concorrência e estabelecer metas operacionais. Os resultados publicados demonstram o comportamento nos cenários medidos.
