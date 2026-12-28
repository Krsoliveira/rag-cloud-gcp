# ADR-0003 — Recuperação e consultas sobre tabelas

- **Status:** Aceito
- **Data:** 2026-12-27

## Contexto

Documentos DOCX e Markdown podem conter tabelas. A extração de texto de PDFs pode perder a relação entre células e cabeçalhos. Perguntas numéricas exigem evidências precisas, e modelos generativos podem errar operações simples.

## Decisão

Manter a representação Markdown de tabelas simples nos trechos, repetir cabeçalhos na segmentação e contextualizar células para embeddings. Usar o Layout Parser do Document AI quando configurado para PDFs. Para perguntas explícitas sobre duas linhas da mesma tabela recuperada, calcular operações suportadas com `BigDecimal` e citar as linhas usadas.

## Alternativas

- Extração somente textual reduz custos de processamento, porém pode perder relações entre células.
- Um banco estruturado de células permitiria agregações mais amplas. Exigiria modelagem, migração e controles adicionais de consulta.
- Delegar todos os cálculos ao modelo simplifica a implementação, mas dificulta verificar resultados numéricos.

## Consequências

O Layout Parser acrescenta custo e latência, e a reingestão é necessária para documentos existentes. Tabelas complexas podem exigir revisão. A calculadora recusa ambiguidades no formato suportado e não garante agregações sobre uma tabela inteira. A recuperação continua sendo feita por trechos.

Consulte [tabelas e avaliação](../rag-tabelas-e-avaliacao.md) para configuração e limites.
