import type { ReactNode } from 'react';

function celulas(linha: string): string[] {
  const texto = linha.trim();
  if (!texto.startsWith('|') || !texto.endsWith('|')) return [];
  return texto
    .slice(1, -1)
    .split(/(?<!\\)\|/)
    .map((celula) => celula.trim().replace(/\\\|/g, '|'));
}

export function TextoComTabelas({ texto }: { texto: string }) {
  const linhas = texto.split('\n');
  const blocos: ReactNode[] = [];
  let textoAtual: string[] = [];
  function despejarTexto() {
    if (textoAtual.length) {
      blocos.push(
        <p className="msg-text" key={blocos.length}>
          {textoAtual.join('\n')}
        </p>,
      );
      textoAtual = [];
    }
  }
  for (let i = 0; i < linhas.length; i++) {
    const cabecalho = celulas(linhas[i]);
    const separador = i + 1 < linhas.length ? celulas(linhas[i + 1]) : [];
    if (
      cabecalho.length < 2 ||
      separador.length !== cabecalho.length ||
      !separador.every((celula) => /^:?-{3,}:?$/.test(celula))
    ) {
      textoAtual.push(linhas[i]);
      continue;
    }
    const linhasTabela: string[][] = [];
    let fim = i + 2;
    while (fim < linhas.length && celulas(linhas[fim]).length === cabecalho.length) {
      linhasTabela.push(celulas(linhas[fim]));
      fim++;
    }
    if (!linhasTabela.length) {
      textoAtual.push(linhas[i]);
      continue;
    }
    despejarTexto();
    blocos.push(
      <div className="table-wrap" key={blocos.length}>
        <table className="data-table">
          <thead>
            <tr>
              {cabecalho.map((c, j) => (
                <th scope="col" key={j}>
                  {c}
                </th>
              ))}
            </tr>
          </thead>
          <tbody>
            {linhasTabela.map((linha, j) => (
              <tr key={j}>
                {linha.map((c, k) => (
                  <td key={k}>{c}</td>
                ))}
              </tr>
            ))}
          </tbody>
        </table>
      </div>,
    );
    i = fim - 1;
  }
  despejarTexto();
  return <>{blocos}</>;
}
