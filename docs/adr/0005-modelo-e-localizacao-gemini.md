# ADR-0005 — Modelo e localização do Gemini

- **Status** Aceito
- **Data** 2026-12-29

## Contexto

O Gemini 2.5 Flash foi aposentado na plataforma Google Cloud. O benchmark com dados sintéticos validou o Gemini 3.5 Flash em `us`, com embeddings em `us-central1`. A escolha da localização afeta disponibilidade, residência e custo.

## Decisão

Usar `gemini-3.5-flash` como modelo padrão. Manter a localização de geração configurável por `GCP_VERTEX_GEMINI_LOCATION`, com a precedência existente sobre `GCP_LOCATION`. Validar combinações conhecidas do modelo padrão na inicialização do adaptador GCP. Preservar as configurações explícitas de modelos personalizados.

## Consequências

Ambientes GCP com localização incompatível precisam ajustar a variável de geração antes de iniciar. O sistema não redireciona solicitações automaticamente. O endpoint `us` é multirregional e deve ser aprovado conforme os requisitos de residência. A disponibilidade e os preços precisam ser revisados ao atualizar o modelo.

Consulte o [benchmark](../benchmark-gemini.md) e o [guia de configuração](../configuracao-gemini.md).
