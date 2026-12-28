# Padrões de código

## Backend Java

- Preserve a direção das dependências da arquitetura hexagonal. O domínio mantém regras independentes de Spring, persistência e clientes GCP. Adaptadores implementam as portas necessárias.
- Mantenha casos de uso responsáveis pela orquestração. Extraia regras coesas e testáveis quando houver uma responsabilidade clara, como a validação de citações.
- Use a formatação Google Java Format configurada no Spotless. Execute `mvn -f backend/pom.xml spotless:check` e `mvn -f backend/pom.xml verify` para conferir estilo, arquitetura e testes.
- Preserve isolamento por usuário, validação de evidências e contratos públicos. Mudanças de autenticação, migrações e infraestrutura exigem análise de impacto e reversão.

## Frontend React e TypeScript

- Mantenha tipos de contrato em `src/types/` e chamadas HTTP em `src/services/`. Compartilhe constantes de domínio da interface quando usadas em mais de um componente.
- Use rótulos em português separados dos valores enviados à API. Preserve estados de carregamento, erro e vazio e associe mensagens de erro aos campos pertinentes.
- Use elementos semânticos e valide interações por teclado. Renderize conteúdo documental como texto sem inserir HTML recebido da API.
- Em `frontend/`, execute `npm run format:check`, `npm run lint`, `npm run typecheck`, `npm test` e `npm run build`.

## Revisão

Inclua testes para alterações de comportamento. Refatorações devem preservar contratos e resultados observáveis. Registre decisões relevantes em [ADRs](adr/README.md) e consulte [qualidade e segurança](qualidade-e-seguranca.md) para os controles do CI.
