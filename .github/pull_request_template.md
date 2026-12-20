## Issue

Closes #

## Problema

<!-- O que motivou a mudança, em 1-3 frases. -->

## O que mudou

<!-- Resumo do que foi alterado e por quê, quando não for óbvio. -->

## Como foi testado

<!-- Comandos e resultado (build, lint, testes). Para tela: conferido no navegador (1280 e 390 px, claro e escuro). -->

## Riscos e rollback

<!-- O que pode dar errado e como desfazer. Migração? Contrato? Autorização? Dado pessoal? -->

## Checklist

- [ ] Self-review feito antes de abrir
- [ ] Até ~400 linhas alteradas (dividir se maior; acima de 800 o CI bloqueia)
- [ ] Refatoração em PR separado da mudança de comportamento
- [ ] Build, lint e testes passando localmente, resultado acima
- [ ] Mudança de comportamento com teste; bug com teste que falhava antes
- [ ] Contrato público só cresceu (nada removido nem renomeado) ou há `/v2`
- [ ] Migração nova (nunca editei uma já aplicada)
- [ ] `.env.example` atualizado se entrou variável nova
- [ ] Spec, ADR e documentação atualizados no mesmo PR quando o comportamento mudou
- [ ] Sem número mágico, sem segredo, sem dado pessoal em log, sem TODO sem issue
