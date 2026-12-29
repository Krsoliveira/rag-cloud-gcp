# Post técnico sobre o RAG Cloud GCP

Texto sugerido para publicação em uma rede profissional.

---

Como criar um assistente documental que mostre de onde vêm suas respostas?

No RAG Cloud GCP, implementei um fluxo que recebe documentos, indexa trechos no PostgreSQL com pgvector e combina busca vetorial e textual com Reciprocal Rank Fusion. O chat verifica as evidências recuperadas e apresenta as citações junto à resposta.

Usei Java e Spring Boot no backend e React com TypeScript na interface. A arquitetura separa os casos de uso dos adaptadores, permitindo executar a demonstração localmente e configurar os serviços GCP quando necessário.

Para avaliar o resultado, medi a recuperação em 24 perguntas sobre oito documentos sintéticos. A busca híbrida alcançou Recall@5 de 100% nesse conjunto. Em outro teste, com Gemini real, 16 respostas tiveram fatos e citações esperados e quatro perguntas sem evidência foram recusadas. O p95 das 20 consultas foi 3,69 s, com custo estimado de US$ 0,1061 para as consultas medidas.

Os conjuntos são pequenos e os custos excluem ingestão e infraestrutura. Documentei os métodos e limites para facilitar a reprodução e a comparação.

O repositório reúne a [demonstração](assets/demo-rag-cloud.mp4), o [diagrama](assets/arquitetura-rag-v2.svg), os [benchmarks](benchmarks-rag.md) e os [ADRs](adr/README.md).

Repositório [RAG Cloud GCP](https://github.com/Krsoliveira/rag-cloud-gcp).
