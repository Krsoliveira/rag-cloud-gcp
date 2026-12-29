# Configuração do Gemini

O backend usa `gemini-3.5-flash` por padrão. O [benchmark publicado](benchmark-gemini.md) validou geração em `us` e embeddings em `us-central1`.

## Variáveis

| Variável | Uso |
| --- | --- |
| `GCP_VERTEX_GEMINI_MODEL` | Modelo de geração. O padrão é `gemini-3.5-flash`. |
| `GCP_VERTEX_GEMINI_LOCATION` | Localização de geração. Quando ausente, usa `GCP_LOCATION`. |
| `GCP_LOCATION` | Localização dos embeddings e valor alternativo da geração. |
| `GCP_VERTEX_EMBEDDING_MODEL` | Modelo de embeddings, padrão `gemini-embedding-001`. |
| `GCP_VERTEX_EMBEDDING_DIM` | Dimensão dos vetores, padrão 768. |

## Exemplo validado

```dotenv
GCP_LOCATION=us-central1
GCP_VERTEX_GEMINI_MODEL=gemini-3.5-flash
GCP_VERTEX_GEMINI_LOCATION=us
```

O endpoint `us` é multirregional. Confirme os requisitos de residência de dados antes de usá-lo. O endpoint `global` não oferece controle sobre a região de processamento. Consulte as [localizações suportadas](https://docs.cloud.google.com/gemini/platform/models/gemini/3-5-flash) e os [endpoints](https://docs.cloud.google.com/gemini/platform/resources/locations).

## Ambientes existentes

Revise as variáveis antes de atualizar. A localização não é alterada automaticamente. Para o modelo padrão, uma localização incompatível impede a inicialização do adaptador GCP e indica a variável a corrigir. Modelos personalizados continuam configuráveis e sua disponibilidade deve ser verificada pelo operador.

O modo `APP_CLOUD_PROVIDER=local` não inicializa o adaptador GCP. Alterar somente o modelo de geração não exige reindexar os documentos. Mudanças no modelo ou na dimensão dos embeddings exigem avaliar a reindexação.

## Custos e ciclo de vida

A geração e os embeddings são cobrados conforme o uso. Para o processamento padrão não global do Gemini 3.5 Flash, a tabela consultada indica US$ 1,65 por milhão de tokens de entrada e US$ 9,90 por milhão de tokens de saída e raciocínio. Confira os [preços atuais](https://cloud.google.com/model-garden/pricing) e o [ciclo de vida dos modelos](https://docs.cloud.google.com/gemini/platform/models/model-versions) antes de implantar.
