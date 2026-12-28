# Qualidade e segurança

## Verificações locais

A partir da raiz, com Java 21, Maven, Node.js e Docker disponíveis

```bash
mvn -B -f backend/pom.xml clean verify
cd frontend
npm ci
npm run lint
npm run typecheck
npm run format:check
npm test
npm run build
npm audit --audit-level=high
```

O `verify` inclui testes JUnit, verificações de arquitetura, integração com PostgreSQL/pgvector via Testcontainers, formatação, cobertura JaCoCo e geração de SBOM CycloneDX do backend. O limiar de cobertura configurado no Maven é 70% de linhas nos pacotes selecionados. Os testes de frontend usam Vitest. Para testar as métricas de recuperação, execute `python3 -B -m unittest discover -s scripts -p 'test_avaliar_recuperacao.py'`. Para avaliar resultados com um arquivo JSONL, consulte o [guia de tabelas e avaliação](rag-tabelas-e-avaliacao.md).

## Controles existentes

| Controle | Implementação | Limite |
|---|---|---|
| Segredos | Gitleaks no CI | Regras e histórico disponíveis influenciam a detecção |
| SAST | Semgrep para Java, TypeScript, React, OWASP e Dockerfile; relatório SARIF no artefato `sast-semgrep-sarif` | Resultados exigem triagem. O artefato pode conter caminhos e trechos de código |
| SAST complementar | CodeQL em repositórios públicos | Depende da disponibilidade do GitHub para o repositório |
| Dependências e configuração | Trivy e auditoria npm, Dependabot | A ausência de achados não garante ausência de vulnerabilidades |
| Imagens | Hadolint e Trivy nas imagens backend e frontend; SBOMs das duas imagens na release | Verificação depende das imagens construídas e da base de vulnerabilidades |
| SBOM | CycloneDX do backend Maven, árvore de dependências npm do frontend, incluindo ferramentas de desenvolvimento, e árvore do repositório no CI. Release inclui SBOMs de aplicações e imagens | `scripts/validar_sbom.py` exige componentes e versão 1.5 ou 1.6. Os escopos dos arquivos diferem |
| DAST | ZAP Baseline e API Scan via OpenAPI em ambiente efêmero. Script verifica autenticação e isolamento entre usuários | O scan de API é ativo e usa identidade de teste. Não cobre toda a superfície nem substitui revisão manual |

Os workflows em `.github/workflows/` são a fonte da execução. As regras do ZAP ficam em `.zap/rules.tsv`. O DAST roda em PRs, pushes nas branches de integração e produção, e semanalmente. A identidade de teste e os documentos são efêmeros. O fluxo agendado verifica o repositório e as SBOMs da última release disponível. A matriz original e as decisões de processo constam no [ADR-0002](adr/0002-fluxo-github-issues-e-ci-seguranca.md).

## Avaliação de recuperação

O job `avaliacao-rag` executa os testes Python das métricas. O Golden Set de integração do backend avalia recuperação com PostgreSQL/pgvector. As métricas de recuperação não medem sozinhas a qualidade da resposta. Consulte [tabelas e avaliação](rag-tabelas-e-avaliacao.md) para executar a avaliação de resultados exportados. Os [cenários de segurança do RAG](validacao-qualidade.md#segurança-do-rag) cobrem isolamento, citações e recusa. Os relatórios são publicados no artefato `avaliacao-seguranca-rag` da CI.

## Triagem

1. Abra o resultado do workflow e identifique o componente, versão e ambiente afetados.
2. Reproduza com dados sintéticos em ambiente autorizado. Avalie exposição, gravidade e versão corrigida.
3. Registre a correção ou exceção com responsável e prazo de revisão. Não exponha detalhes exploráveis em issues públicas.
4. Execute novamente o controle afetado e registre a evidência no PR.

DAST ativo deve ocorrer apenas em ambiente isolado e autorizado. Verificações automatizadas complementam testes de autorização por objeto, isolamento multiusuário, validação de upload e revisão de instruções em documentos.

O script `scripts/testar_api_seguranca.py` cria usuários e documentos sintéticos e verifica controles de acesso na API local. Execute-o apenas contra uma instância descartável em `127.0.0.1`, com porta explícita via `--url`. O script não remove os usuários criados. O ZAP usa o contrato OpenAPI habilitado apenas no contêiner efêmero do workflow. O scan não deve ser direcionado a produção.

Para conferir uma SBOM local, execute `python3 scripts/validar_sbom.py caminho/arquivo.cdx.json`. A validação confere formato, versão compatível e presença de componentes. Ela não substitui a análise de vulnerabilidades do Trivy.
