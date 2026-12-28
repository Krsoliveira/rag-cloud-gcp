# Avaliação de CVE-2026-142242

O advisory descreve exaustão de memória na descompressão de JWE. O adaptador da aplicação aceita somente JWS compacto HS256, sem compressão, e não configura chave de descriptografia. Os testes de `JwtTokenAdapterTest` verificam tokens válidos, expirados, malformados, comprimidos e com algoritmo alternativo.

O OpenVEX identifica apenas `jjwt-impl:0.13.0` e esta CVE. O workflow agendado aplica a declaração somente à revisão atual após verificar o escopo de uso e executar os testes. O script verifica os arquivos Java que referenciam JJWT. Mudanças no adaptador, nas dependências ou na forma de autenticação exigem nova análise do VEX.

As SBOMs de releases anteriores continuam sendo verificadas sem esse VEX. A release `v0.2.0` preserva o código anterior. Uma nova release com a correção será necessária para substituir a última release verificada. A análise deve ser revista quando houver versão corrigida da biblioteca.

Referências

- [Advisory](https://osv.dev/vulnerability/CVE-2026-142242)
- [VEX no Trivy](https://trivy.dev/docs/v0.69/guide/supply-chain/vex/file/)

Para reverter a alteração, reverta o commit e remova a aplicação do VEX junto com os controles JWT. Reavalie a exposição antes de qualquer promoção.
