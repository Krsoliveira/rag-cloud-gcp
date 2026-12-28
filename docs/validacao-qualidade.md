# Validação de qualidade e staging

## Recuperação e tabelas

O conjunto versionado em `backend/src/test/resources/golden/tabelas.json` usa dados sintéticos.
A integração ingere os documentos e verifica respostas numéricas e o documento citado.
Execute `mvn -B -f backend/pom.xml clean verify` com Docker disponível.

O avaliador JSONL aceita `valor_esperado` e `valor_obtido` como números decimais com ponto.
Para citações, informe `citacoes_esperadas` e `citacoes_obtidas` como IDs de fontes.
A validade exige pelo menos uma fonte e nenhuma fonte fora do conjunto permitido.
Use `--baseline arquivo.json --tolerancia 0.01` para bloquear regressões nas métricas presentes.
Os resultados devem vir da execução avaliada.

## Reordenação

A integração exporta candidatos sintéticos reais para `backend/target/rag-candidatos.jsonl`.
Execute `python scripts/comparar_ordenacao.py backend/target/rag-candidatos.jsonl --k 5`.
O relatório compara RRF e cobertura lexical, registra tempo de CPU observado e informa chamadas adicionais ao modelo.
A alternativa lexical é experimental e permanece fora do caminho de produção.
O conjunto pequeno não demonstra ganho em documentos reais. Amplie a amostra antes de decidir adoção.

Na execução local com pgvector, seis perguntas sintéticas produziram Recall@5 e MRR@5
iguais a 1,0 em ambas as ordens. A reordenação lexical acrescentou cerca de 0,28 ms por
pergunta nessa execução, sem chamadas adicionais ao modelo. A decisão é manter RRF em produção.
O tempo depende da máquina e deve ser medido novamente em cada ambiente.

## Layout Parser

Gere PDFs pesquisáveis com `python scripts/benchmark_layout.py gerar DIRETORIO`.
Os casos e as linhas esperadas estão em `avaliacoes/layout/casos.json`.
Para cada extrator, registre uma linha JSONL por caso com `extrator`, `caso`, `linhas`,
`latencia_ms` e, quando disponível, `custo_estimado` na mesma moeda.
Execute `python scripts/benchmark_layout.py comparar RESULTADOS.jsonl`.
O relatório compara precisão e recall de linhas, latência e custo informado.
O teste com Layout Parser requer processador configurado, documentos sintéticos e autorização de uso faturável.
Sem resultados de ambos os extratores não há conclusão de ganho.

## Segurança do RAG

O contexto enviado ao Vertex escapa delimitadores presentes no conteúdo e na seção.
Os testes verificam que documentos não conseguem encerrar os elementos delimitadores.
A validação de citações e o filtro por usuário continuam ativos.
A proteção estrutural reduz ambiguidades e não garante resistência a toda injeção de instruções.
A avaliação comportamental com o modelo real exige revisão de respostas e fontes em staging.

## GCP

A partir de uma sessão autenticada, execute
`scripts/validar-staging-gcp.ps1 -Project PROJETO -Region REGIAO -Queue FILA -Service SERVICO -ServiceAccount EMAIL`.
O script verifica ADC, projeto e existência dos recursos por comandos somente leitura.
A identidade do CLI pode diferir da identidade ADC. Revise IAM de ambas.
Em staging autorizado, configure audiência OIDC e conta de serviço, envie uma ingestão de teste
e confirme a conclusão pelo Cloud Tasks. Verifique rejeição de identidade, audiência e validade
incorretas com testes controlados. Não registre tokens, chaves ou documentos reais.

## Proveniência

A release gera SHA-256 dos quatro SBOMs e atesta a proveniência dos arquivos SBOM no workflow de release.
A rotina agendada verifica os checksums e a identidade do workflow antes de executar Trivy.
A atestação cobre os arquivos SBOM publicados. A distribuição de imagens por registro exige
atestação própria das imagens por digest quando esse fluxo for implantado.
Releases antigas sem manifesto e atestações precisam de uma nova release compatível.

Para releases legadas sem manifesto, a rotina sinaliza a limitação e verifica os SBOMs da revisão atual.
