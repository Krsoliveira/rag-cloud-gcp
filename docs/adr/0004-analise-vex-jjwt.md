# ADR-0004 — Mitigação de compressão JWT e avaliação VEX

- **Status:** Aceito
- **Data:** 2026-12-28

## Contexto

O Trivy identifica a CVE-2026-142242 em `jjwt-impl:0.13.0`. O advisory descreve exaustão de memória na descompressão de JWE. A aplicação emite e valida JWS HS256 e não configura uma chave de descriptografia JWE. A dependência permanece na SBOM.

## Decisão

Aceitar somente JWS compacto HS256, com a compressão desabilitada no parser. Manter testes de tokens válidos, expirados, inválidos, comprimidos e de outro algoritmo. Registrar a avaliação OpenVEX de versão específica em `security/`.

O workflow valida os controles antes de usar o VEX da revisão atual. Para releases, verifica a origem atestada dos SBOMs, extrai o VEX do commit da tag e confere a equivalência dos controles avaliados. Preserva os relatórios brutos do Trivy para auditoria.

## Alternativas

- Atualizar a biblioteca quando houver versão corrigida e validada. Acompanhar o advisory até lá.
- Remover a biblioteca exigiria substituir a implementação de assinatura e validar a compatibilidade dos tokens existentes.
- Ignorar a CVE globalmente esconderia ocorrências fora do contexto avaliado.

## Consequências

A avaliação depende dos controles e da origem verificável da release. Uma alteração nesses controles exige nova análise. Releases sem VEX continuam sob verificação estrita. Os relatórios brutos podem continuar mostrando a CVE.

Consulte a [avaliação local](../../security/README.md) e o [advisory](https://osv.dev/vulnerability/CVE-2026-142242).
