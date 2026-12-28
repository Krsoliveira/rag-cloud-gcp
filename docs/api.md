# Guia da API

A API HTTP usa JSON sob `/api/v1`. As rotas de dados exigem `Authorization: Bearer <accessToken>`. O identificador do usuário vem do token validado no servidor. Use dados fictícios em exemplos e testes.

## Autenticação

| Método e rota | Entrada | Resultado |
|---|---|---|
| `POST /api/v1/auth/registrar` | `email`, `nome`, `senha` | 201 com usuário e tokens |
| `POST /api/v1/auth/login` | `email`, `senha` | Tokens e resumo do usuário |
| `POST /api/v1/auth/refresh` | `refreshToken` | Novo par de tokens |
| `POST /api/v1/auth/logout` | `refreshToken` opcional | 204 |
| `GET /api/v1/usuarios/me` | Token de acesso | Perfil autenticado |
| `POST /api/v1/usuarios/me/senha` | `senhaAtual`, `novaSenha` | 204 |

O cadastro exige senha entre 10 e 128 caracteres. Nunca registre ou compartilhe tokens. Após alterar a senha, autentique-se novamente.

## Documentos

| Método e rota | Entrada | Resultado |
|---|---|---|
| `POST /api/v1/documentos` | Multipart `arquivo` e `categoria` opcional | 202 com metadados e status |
| `GET /api/v1/documentos` | `categoria`, `pagina`, `tamanho` opcionais | Página de documentos |
| `GET /api/v1/documentos/{id}` | Identificador | Metadados do documento |
| `GET /api/v1/documentos/{id}/chunks` | `pagina`, `tamanho` opcionais | Página de trechos |
| `DELETE /api/v1/documentos/{id}` | Identificador | 204 |

Os formatos aceitos são PDF, DOCX, TXT e Markdown. A indexação ocorre em segundo plano. Consulte o status antes de pesquisar o documento.

## Busca e conversa

`POST /api/v1/busca` aceita `pergunta`, `categoria` opcional e `topK` entre 1 e 20. Retorna resultados com conteúdo, metadados e pontuações de recuperação.

`POST /api/v1/chat` aceita `pergunta`, `conversaId`, `categoria` e `topK`. Os últimos três campos são opcionais. Exemplo de corpo

```json
{
  "pergunta": "Qual foi o crescimento percentual de 2024 para 2025 na coluna Receita?",
  "categoria": "estudos",
  "topK": 5
}
```

A resposta inclui `conversaId`, `resposta`, `evidenciaSuficiente` e `citacoes`. Uma resposta sem evidência suficiente deve ser apresentada como tal. Consulte [tabelas e avaliação](rag-tabelas-e-avaliacao.md) para as operações numéricas suportadas.

`GET /api/v1/conversas` lista conversas com paginação. `GET /api/v1/conversas/{id}/mensagens` retorna as mensagens da conversa autorizada.

## Erros e saúde

Erros HTTP são apresentados em Problem Details. Use o identificador de correlação para diagnóstico sem registrar o conteúdo dos documentos. As rotas públicas `/health`, `/health/liveness` e `/health/readiness` informam o estado do serviço.

A interface Swagger e o documento OpenAPI são habilitados no perfil de desenvolvimento. Os perfis de produção mantêm essas rotas desabilitadas por padrão.
