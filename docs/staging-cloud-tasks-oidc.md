# Validação de ingestão assíncrona em staging

A [issue #9](https://github.com/Krsoliveira/rag-cloud-gcp/issues/9) acompanha a validação do fluxo de upload, enfileiramento, entrega autenticada ao worker e indexação. Use um projeto de teste autorizado, dados sintéticos e recursos isolados.

## Configuração

- Mantenha o serviço Cloud Run privado, com verificação IAM de invocação ativa.
- Use uma conta de execução do backend e outra para identificar a tarefa. A conta OIDC precisa pertencer ao mesmo projeto da fila.
- Configure `GCP_TASKS_LOCATION`, `GCP_TASKS_QUEUE`, `GCP_TASKS_SERVICE_ACCOUNT_EMAIL` e `GCP_TASKS_WORKER_URL`. Use a URL HTTPS base do serviço em `GCP_TASKS_OIDC_AUDIENCE` e acrescente `/api/v1/internal/ingestao/processar` apenas à URL do worker.
- Proteja as credenciais do PostgreSQL e a chave de assinatura da aplicação no Secret Manager. Para Cloud SQL, use o Auth Proxy ou o conector Java e habilite a extensão `vector` com a identidade responsável pelas migrações.
- Use um documento Markdown sintético para testar a fila e o índice. O Vertex AI gera os embeddings nesse fluxo. A rota de busca híbrida permite conferir a recuperação sem gerar uma resposta do Gemini ou acionar Document AI.

## Permissões por identidade

| Identidade | Permissão | Escopo |
| --- | --- | --- |
| Conta de execução do backend | `roles/cloudtasks.enqueuer` | Fila de staging |
| Conta de execução do backend | `roles/iam.serviceAccountUser`, para `iam.serviceAccounts.actAs` | Conta OIDC da tarefa |
| Conta OIDC da tarefa | `roles/run.invoker` | Serviço Cloud Run de staging |
| Agente de serviço do Cloud Tasks | `roles/cloudtasks.serviceAgent` e, conforme a configuração de tarefas HTTP, `roles/iam.serviceAccountUser` | Papel do agente no projeto e permissão de uso na conta OIDC específica |
| Conta de execução do backend | Permissões de leitura, gravação e exclusão de objetos, como `roles/storage.objectUser` | Bucket exclusivo de staging |
| Conta de execução do backend | `aiplatform.endpoints.predict` | Projeto que consome o modelo de embeddings |
| Conta de execução do backend | `roles/cloudsql.client` | Projeto ou instância com condição IAM, quando suportada |
| Conta de execução do backend | `roles/secretmanager.secretAccessor` | Apenas os segredos que o serviço lê |
| Operador de teste | `roles/run.invoker` e, se for preciso emitir tokens de teste, `roles/iam.serviceAccountOpenIdTokenCreator` | Serviço e conta de teste específicos. Revogue a concessão temporária após o teste. |

Use ADC com a identidade do Cloud Run. Acesso de implantação, gestão da fila e administração do banco pertencem ao operador ou à automação de provisionamento. Consulte [tarefas HTTP autenticadas](https://docs.cloud.google.com/tasks/docs/creating-http-target-tasks), [autenticação entre serviços no Cloud Run](https://docs.cloud.google.com/run/docs/authenticating/service-to-service) e [conexão do Cloud Run ao Cloud SQL](https://docs.cloud.google.com/sql/docs/postgres/connect-run).

## Como executar a verificação

1. Configure uma fila com registro de todas as tentativas durante a validação. Limite a concorrência e as retentativas para que falhas de configuração não gerem entregas indefinidamente.
2. Cadastre um usuário fictício e faça upload do [Markdown sintético usado no teste](fixtures/staging-oidc-agenda.md) pelo endpoint `POST /api/v1/documentos`. Em serviço privado, use o token de invocação do Cloud Run em `X-Serverless-Authorization` e o JWT da aplicação em `Authorization`.
3. Acompanhe `GET /api/v1/documentos/{id}` até `INDEXADO`, confira a entrega correspondente nos logs do Cloud Tasks e confirme os chunks em `GET /api/v1/documentos/{id}/chunks`. Pesquise termos específicos do documento em `POST /api/v1/busca`.
4. Verifique o worker com credenciais emitidas pelo Google para staging. Use um token de invocação válido em `X-Serverless-Authorization` para chegar à aplicação. Em `Authorization`, teste separadamente a ausência de token, audiência distinta, outra identidade e um token que expirou naturalmente. Use o mesmo payload já indexado para que uma eventual aceitação seja idempotente.
5. Correlacione os logs pelo ID da requisição e guarde somente horários, status e totais. Remova o ambiente temporário e revogue as permissões de teste.

## Evidências a coletar

| Cenário | Resultado esperado |
| --- | --- |
| Upload por usuário de teste | HTTP 202 e documento no fluxo assíncrono |
| Entrega do Cloud Tasks com audiência e conta configuradas | HTTP 200 no worker e documento no estado `INDEXADO` |
| Consulta ao índice | Ao menos um chunk e fonte do documento sintético |
| Token expirado, audiência distinta ou outra identidade | Rejeição por IAM ou pelo verificador do worker, sem alteração no documento |
| Limpeza | Fila, serviço, banco, objetos, imagens e segredos temporários removidos. Concessões temporárias revogadas. |

Correlacione upload, tentativa da fila e entrega ao worker pelo ID de correlação. Registre o status HTTP, a etapa que rejeitou a chamada e o estado do documento. O status HTTP 200 do worker precisa ser acompanhado da confirmação de `INDEXADO`, pois erros definitivos também podem retornar 200 para interromper retentativas.

## Inventário inicial

A consulta somente leitura ao projeto de teste confirmou as APIs de Cloud Run, Cloud Tasks, Artifact Registry, Storage, Vertex AI e Document AI habilitadas. Em `us-central1` não foram listados serviços Cloud Run, filas Cloud Tasks ou repositórios do Artifact Registry. A API Cloud SQL Admin estava desabilitada. O inventário confirma os pré-requisitos que precisam ser provisionados para o teste, sem comprovar entrega ou indexação em nuvem.

O backend foi construído localmente a partir da revisão 4d85be0. Os três testes de WorkerOidcFilterTest passaram. Eles exercitam o filtro com um verificador simulado e a seleção da identidade permitida. A confirmação de validade, audiência e entrega com tokens reais continua pendente de staging.

## Execução em 28/12/2026

A revisão de código `4d85be0` rodou em Cloud Run privado, na região `us-central1`, com uma instância máxima e escala mínima zero. O staging usou PostgreSQL 17 com pgvector em Cloud SQL dedicado, conectado por Cloud SQL Auth Proxy, e um bucket com acesso público bloqueado. O teste usou uma conta de execução para armazenamento, fila, embeddings e conexão SQL, e uma conta distinta para o OIDC da entrega. O serviço manteve a verificação IAM de invocação ativa.

A conta de execução recebeu `aiplatform.endpoints.predict` por um papel personalizado temporário, `roles/cloudsql.client` no projeto, acesso aos dois segredos e acesso ao bucket e à fila específicos. O banco isolado usou seu próprio usuário `postgres` para as migrações Flyway e a aplicação. Para um ambiente persistente, separe a identidade de migração do usuário usado em execução.

| Verificação observada | Resultado |
| --- | --- |
| Chamada sem autenticação ao Cloud Run | HTTP 403 |
| Readiness com a conta autorizada | HTTP 200 |
| Cadastro fictício e upload Markdown | HTTP 201 e HTTP 202 |
| Fila com OIDC e audiência base do serviço | Uma criação, uma tentativa de aproximadamente 0,78 s e status `OK`; o Cloud Run registrou HTTP 200 do Cloud Tasks no worker |
| Documento e índice | `INDEXADO` na primeira confirmação, cerca de 3,7 s após o HTTP 202; um chunk persistido e encontrado pela busca híbrida |
| Worker sem token, com outra audiência ou com outra identidade Google | HTTP 401 em cada cenário, usando o gate IAM autenticado separadamente |
| Controle positivo para a expiração | O token Google inicial, ainda válido, retornou HTTP 200 em um documento já indexado |
| Mesmo token após a expiração natural | HTTP 401, 76 s após o vencimento; a invocação do Cloud Run usou um token válido separado |

A ingestão e a busca usaram embeddings do Vertex AI. O Markdown dispensou OCR, e a validação terminou na busca híbrida, antes da geração com Gemini. Os tempos são de uma única execução funcional.

### Encerramento

Após o teste, foram removidos a fila, o serviço, a instância Cloud SQL, o bucket e seu objeto sintético, o repositório de imagens, os segredos, as duas contas temporárias e as concessões IAM criadas para o staging. O Cloud SQL usou `db-f1-micro` zonal, sem backups automáticos. O inventário final, cerca de 68 minutos após o início, confirmou a ausência dos recursos temporários. As APIs de Cloud SQL Admin e Secret Manager voltaram ao estado anterior. A janela autorizada foi de até duas horas e US$ 2,00. Os valores cobrados por serviço dependem do faturamento do projeto. Consulte os preços publicados de [Cloud SQL](https://cloud.google.com/sql/pricing), [Cloud Run](https://cloud.google.com/run/pricing) e [Cloud Tasks](https://cloud.google.com/tasks/pricing).
