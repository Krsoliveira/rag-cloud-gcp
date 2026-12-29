# Runbook operacional

## Escopo

Este guia descreve diagnóstico local e procedimentos de recuperação. Recursos de nuvem precisam de acesso autorizado ao projeto e de uma janela de mudança. Não copie tokens, conteúdo de documentos ou dados pessoais para tickets ou logs.

## Verificação inicial

1. Consulte `GET /health`, `GET /health/liveness` e `GET /health/readiness`. Readiness inclui a conexão com o banco.
2. No ambiente local, confira `docker compose ps` e `docker compose logs --tail 100 postgres`. Consulte os logs do processo backend pelo identificador de correlação.
3. Confira o perfil e as variáveis de ambiente do processo. O perfil Maven de desenvolvimento usa adaptadores locais por padrão. Em nuvem, confira a identidade de serviço e as permissões nos recursos específicos.

## Falhas de ingestão

- **Aguardando ou processando:** confira a disponibilidade do banco e, em GCP, a fila Cloud Tasks, o endpoint do worker, a identidade OIDC e os registros de entrega. Confira se há retentativas ou tarefas pendentes antes de reenviar.
- **Erro:** consulte o status do documento e o identificador de correlação. Verifique formato, tamanho e acesso ao armazenamento. PDFs sem texto dependem do OCR configurado em GCP. O adaptador local não realiza OCR.
- **Tabelas de PDF incorretas:** confira o texto recuperado e se o Layout Parser está configurado. O PDFBox não preserva necessariamente a disposição das células. A ativação do parser exige reingestão para documentos existentes. Consulte [tabelas e avaliação](rag-tabelas-e-avaliacao.md).

## Falhas de consulta

- Confirme usuário, categoria e status de indexação. A busca aplica isolamento por usuário.
- Verifique a disponibilidade do serviço de embeddings e a versão do modelo registrada nos trechos.
- Consulte o inspetor de trechos e as citações. Uma resposta sem evidência suficiente pode indicar recuperação vazia, limiar de política ou citação inválida.

## Backup e restauração local

Os comandos abaixo usam os nomes padrão do Compose. Ajuste usuário e banco para o ambiente. Trate a cópia como dado sensível, armazene-a em local protegido e mantenha uma política de retenção.

```bash
docker compose exec -T postgres pg_dump -U rag_app -d rag_cloud -Fc -f /tmp/rag-cloud-backup.dump
docker compose cp postgres:/tmp/rag-cloud-backup.dump ./rag-cloud-backup.dump
```

Valide a restauração em banco novo e isolado. Os comandos seguintes criam um banco de verificação, preservando o banco original.

```bash
docker compose exec -T postgres createdb -U rag_app rag_cloud_restore_check
docker compose cp ./rag-cloud-backup.dump postgres:/tmp/rag-cloud-restore.dump
docker compose exec -T postgres pg_restore -U rag_app -d rag_cloud_restore_check --no-owner --no-privileges /tmp/rag-cloud-restore.dump
```

Confira migrações, contagens e uma consulta com dados de teste. O banco não contém os arquivos armazenados no volume local ou no Cloud Storage. Inclua esses arquivos no plano de backup e restauração. Remova cópias temporárias conforme a política de retenção.

## Nuvem e reversão

### Identidade do worker de ingestão

Configure `GCP_TASKS_WORKER_URL` com a URL HTTPS do endpoint `/api/v1/internal/ingestao/processar` e `GCP_TASKS_SERVICE_ACCOUNT_EMAIL` com a conta de serviço autorizada. O backend verifica emissor, audiência, validade e e-mail verificado do token OIDC. Sem conta e audiência válidas, o worker recusa a chamada.

`GCP_TASKS_OIDC_AUDIENCE` define a audiência esperada e enviada pelo Cloud Tasks. Sem esse valor, a URL completa do worker é usada. Em Cloud Run com autenticação IAM, configure a audiência aceita pelo serviço, em geral a URL base do serviço, sem o caminho do endpoint. A conta de serviço precisa de permissão para invocar o serviço, e o agente do Cloud Tasks precisa poder emitir o token para ela. Verifique as políticas IAM e as restrições de ingresso antes de promover a revisão.

Se as entregas falharem, confira a audiência, o e-mail da conta, as permissões e os logs da fila. Teste uma entrega real com documentos sintéticos. Consulte a [validação em staging com Cloud Tasks e OIDC](staging-cloud-tasks-oidc.md) para os passos, as permissões por identidade e os resultados observados.

### Recuperação de revisão

Antes de uma alteração, registre a revisão ativa, a versão do esquema, os recursos afetados e o ponto de recuperação. Valide backups e permissões de restauração. Em Cloud Run, confira as revisões e o tráfego no console com a identidade autorizada. Se necessário, redirecione o tráfego para uma revisão previamente validada e confirme readiness e uma consulta de teste.

Migrações de banco e alterações de embeddings podem impedir a reversão apenas da aplicação. Avalie compatibilidade e restauração em ambiente isolado antes de alterar dados. Registre o incidente e as ações executadas sem dados pessoais.
