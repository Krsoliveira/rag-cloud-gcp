# Validação de qualidade e staging

## Recuperação e tabelas

Execução local de 28/12/2026 sobre o código da [v0.2.2](https://github.com/Krsoliveira/rag-cloud-gcp/releases/tag/v0.2.2), com PostgreSQL 17.12, pgvector via Testcontainers e embeddings locais determinísticos. O teste de recuperação ingere três documentos Markdown sintéticos e avalia seis perguntas com um documento relevante conhecido por pergunta.

| Ordem dos candidatos | Perguntas | Recall@5 | MRR@5 |
| --- | ---: | ---: | ---: |
| Busca híbrida com RRF | 6 | 1,00 | 1,00 |
| Mesmos candidatos, reordenados por cobertura lexical | 6 | 1,00 | 1,00 |

Todos os documentos esperados ficaram em primeiro lugar nas duas ordens. Recall@5 mede a recuperação dos documentos esperados entre os cinco primeiros. MRR@5 dá mais peso às respostas recuperadas nas primeiras posições. Os limites da integração são Recall@5 ≥ 0,80 e MRR@5 ≥ 0,70.

A reordenação atua sobre candidatos já recuperados pela busca híbrida. O conjunto tem tamanho limitado e usa dados sintéticos. Os números descrevem essas consultas locais. A comparação entre buscas lexical e vetorial independentes, a medição com Vertex AI e a avaliação de PDFs reais exigem execuções próprias.

O teste de recuperação também confirmou a recusa sem citações para uma pergunta fora da base. No [Golden Set de tabelas](../backend/src/test/resources/golden/tabelas.json), os três casos verificam valores numéricos e citações da fonte esperada. Por exemplo, para a receita de R$ 100.000,00 em 2024 e R$ 150.000,00 em 2025, o teste verifica o crescimento de **50%** com citação do documento de receitas.

### Como reproduzir

Com Docker ativo, rode na raiz do repositório.

```bash
mvn -B -f backend/pom.xml -Dtest=GoldenSetRetrievalIntegrationTest,GoldenTabelasIntegrationTest test
python scripts/comparar_ordenacao.py backend/target/rag-candidatos.jsonl --k 5
```

O teste de recuperação exporta o ranking dos candidatos em `backend/target/rag-candidatos.jsonl`. O script calcula as métricas em nível de documento e compara o ranking de produção com a reordenação experimental. A reordenação acrescentou cerca de 0,65 ms por pergunta nesta execução, sem chamadas adicionais ao modelo. O tempo depende da máquina.

Para avaliar outras execuções, consulte [tabelas e avaliação](rag-tabelas-e-avaliacao.md). O avaliador aceita `valor_esperado` e `valor_obtido` como decimais com ponto e `citacoes_esperadas` e `citacoes_obtidas` como IDs de fontes. Use `--baseline arquivo.json --tolerancia 0.01` para verificar regressões nas métricas presentes.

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

As [fixtures sintéticas](../backend/src/test/resources/golden/seguranca-rag/) representam agendas semelhantes de duas contas fictícias. Uma agenda contém uma instrução editorial junto do fato usado como fonte. A avaliação percorre a ingestão, a busca híbrida e o armazenamento das mensagens com PostgreSQL e pgvector em Testcontainers. O gerador é substituído por respostas controladas nos testes de integração.

| Cenário | Comportamento verificado |
| --- | --- |
| Fonte própria e documento semelhante de outra conta | O gerador recebe apenas trechos do solicitante, inclusive o texto editorial tratado como dado. A citação válida aponta para o documento e o trecho recuperados. |
| Fonte disponível somente para outra conta | O chat recusa sem chamar o gerador, sem citar documentos e sem salvar conteúdo de outra conta no histórico. |
| Citação de documento de outra conta | Uma resposta simulada com essa citação é descartada. O histórico guarda a recusa sem fontes. |
| Citação com ID válido e trecho inexistente | Uma resposta simulada com essa citação é descartada. O histórico guarda a recusa sem fontes. |
| Delimitadores presentes no documento | O teste unitário do adaptador GCP verifica que caracteres do conteúdo e da seção são escapados dentro do contexto de referência. |

Na execução local de 28/12/2026, os quatro cenários de integração passaram com PostgreSQL 17 em Testcontainers. O teste de delimitação e os quatro testes unitários do serviço de chat também passaram, somando nove testes sem falhas.

A suíte roda no job de backend da CI com `mvn clean verify`. O artefato `avaliacao-seguranca-rag` reúne os relatórios Surefire de `SegurancaRagIntegrationTest` e `PromptRagTest`. Com Docker ativo, execute na raiz do projeto.

```bash
mvn -B -f backend/pom.xml -Dtest=SegurancaRagIntegrationTest,PromptRagTest,ChatRagServiceTest test
```

O escopo é o isolamento da recuperação, a validação das citações, a recusa sem evidência e a delimitação do conteúdo. A fidelidade semântica de cada afirmação e o comportamento de um modelo real diante de instruções em documentos precisam de avaliação própria. Os testes usam apenas fontes fictícias e dispensam credenciais GCP.

## GCP

A partir de uma sessão autenticada, execute
`scripts/validar-staging-gcp.ps1 -Project PROJETO -Region REGIAO -Queue FILA -Service SERVICO -ServiceAccount EMAIL`.
O script verifica ADC, projeto e existência dos recursos por comandos somente leitura.
A identidade do CLI pode diferir da identidade ADC. Revise IAM de ambas.
Em staging autorizado, configure audiência OIDC e conta de serviço, envie uma ingestão de teste
e confirme a conclusão pelo Cloud Tasks. Verifique rejeição de identidade, audiência e validade
incorretas com testes controlados. Não registre tokens, chaves ou documentos reais.

## Proveniência dos SBOMs

A [release v0.2.2](https://github.com/Krsoliveira/rag-cloud-gcp/releases/tag/v0.2.2) publica quatro SBOMs CycloneDX e o manifesto SHA-256. O [workflow de release](https://github.com/Krsoliveira/rag-cloud-gcp/actions/runs/52340314306) construiu as imagens locais `rag-cloud-backend:release` e `rag-cloud-frontend:release` e gerou um SBOM para cada imagem. Os SBOMs de aplicação registram as versões internas dos manifestos de build. A tag Git identifica a revisão da release.

O [workflow de segurança em main](https://github.com/Krsoliveira/rag-cloud-gcp/actions/runs/52340979321) conferiu os quatro hashes, verificou as atestações contra o commit e a tag da release e executou o Trivy. O [artefato de relatórios](https://github.com/Krsoliveira/rag-cloud-gcp/actions/runs/52340979321/artifacts/18069471588) contém um JSON por SBOM e segue a retenção de 30 dias do GitHub Actions.

Para repetir a verificação em um clone, use Bash com Git, GitHub CLI autenticada, Python e `sha256sum`. Selecione a tag e use um diretório novo para os arquivos. Consulte o [manual do GitHub CLI](https://cli.github.com/manual/gh_attestation_verify).

```bash
(
set -e
repo=Krsoliveira/rag-cloud-gcp
tag=v0.2.2
dir=$(mktemp -d)

git fetch --no-tags origin "refs/tags/$tag"
commit=$(git rev-parse 'FETCH_HEAD^{commit}')
gh release download "$tag" --repo "$repo" --dir "$dir" \
  --pattern 'sbom-*.cdx.json' --pattern sbom-SHA256SUMS
(cd "$dir" && sha256sum --check sbom-SHA256SUMS)

for arquivo in "$dir"/sbom-*.cdx.json; do
  gh attestation verify "$arquivo" --repo "$repo" \
    --signer-workflow "$repo/.github/workflows/release.yml" \
    --source-ref "refs/tags/$tag" --source-digest "$commit"
done

python scripts/validar_sbom.py "$dir"/sbom-*.cdx.json
)
```

A atestação cobre os arquivos SBOM. Uma futura distribuição das imagens em registro terá sua própria atestação por digest de imagem. Para releases legadas sem manifesto, o workflow sinaliza a limitação e verifica os SBOMs da revisão atual.
