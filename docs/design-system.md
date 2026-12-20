# Design System — rag-cloud-gcp

Identidade visual e padrão de qualidade da interface web (`frontend/`). Tokens declarados em [`frontend/src/styles/tokens.css`](../frontend/src/styles/tokens.css).

## 1. Arquitetura de tokens (3 camadas)

1. **Primitivos:** escala neutra slate (`--slate-50` a `--slate-950`), azul institucional (`--blue-600`, `--blue-700`, `--blue-400`), feedback (verde, âmbar, vermelho) e escala de espaçamento base `4px/8px` (`--space-1` = 4px até `--space-10` = 40px).
2. **Semânticos (`:root` e `:root[data-theme="dark"]`):** `--color-bg`, `--color-surface`, `--color-surface-elevated`, `--color-border`, `--color-text-primary`, `--color-text-secondary`, `--color-action-primary`, `--color-action-primary-hover`, `--color-success`, `--color-warning`, `--color-error`.
3. **Componente:** botões, badges de status (`INDEXADO`, `PROCESSANDO`, `AGUARDANDO`, `ERRO`), inputs, cartões de citação e métricas `tabular-nums`.

As telas usam exclusivamente tokens semânticos — alternar claro/escuro não exige alterar componentes.

## 2. Tipografia e ritmo

- Fonte do sistema com fallback limpo (`Inter, system-ui, -apple-system, sans-serif`).
- Monoespaçada para IDs curtos, trechos de código e hashes (`ui-monospace, SFMono-Regular, monospace`).
- `font-variant-numeric: tabular-nums` obrigatório em tamanhos de arquivo, contagens de tokens e scores (RRF, vetorial e lexical).
- Largura de leitura confortável para mensagens do chat (60–80 caracteres) e `line-height: 1.5`.

## 3. Estados obrigatórios por tela

| Tela | Estados tratados |
|---|---|
| Autenticação | Envio desabilitado em progresso, erro inline (`role="alert"`) preservando dados digitados, mensagem clara para 429 |
| Documentos e Chunks | Carregando (esqueleto), vazio inicial com CTA, vazio por filtro com `"Limpar filtro"`, erro com `"Tentar novamente"`, confirmação inline destrutiva |
| Busca híbrida | Vazio inicial, sem resultados, carregando, erro, scores tabulares |
| Chat RAG | Boas-vindas com sugestões, carregando resposta, citações verificadas, recusa transparente (`evidenciaSuficiente=false`), erro |

## 4. Acessibilidade e responsividade (WCAG 2.2 AA)

- Labels explícitas (`htmlFor`) em todos os campos; placeholder nunca substitui rótulo.
- Navegação completa por teclado com `:focus-visible` de alto contraste.
- `select option` estilizado com tokens opacos para legibilidade no tema escuro.
- `prefers-reduced-motion: reduce` desativa transições.
- Zero rolagem horizontal em `390×844` (reflow limpo em mobile).
- Zero `dangerouslySetInnerHTML`: todas as respostas de IA e trechos de documentos são renderizados como texto seguro via JSX.
