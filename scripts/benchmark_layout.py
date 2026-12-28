"""Gera PDFs sintéticos e compara extrações de tabelas registradas em JSONL."""
import argparse
from collections import Counter
import json
from pathlib import Path


def pdf(paginas):
    # PDF mínimo com texto pesquisável e grade. As coordenadas são determinísticas.
    objetos = [b"", b"", b"<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>"]
    ids = []
    for linhas in paginas:
        comandos = ["0.5 w"]
        for i, linha in enumerate(linhas):
            y = 730 - i * 28
            for j, celula in enumerate(linha):
                texto = str(celula).replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)")
                comandos.append(f"BT /F1 12 Tf {50 + j * 150} {y} Td ({texto}) Tj ET")
            comandos.append(f"40 {y - 8} m {40 + len(linha) * 150} {y - 8} l S")
        for j in range(max(map(len, linhas)) + 1):
            x = 40 + j * 150
            comandos.append(f"{x} 738 m {x} {738 - len(linhas) * 28} l S")
        conteudo = "\n".join(comandos).encode("ascii")
        pagina_id = len(objetos) + 1
        stream_id = pagina_id + 1
        ids.append(pagina_id)
        objetos.append(f"<< /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] /Resources << /Font << /F1 3 0 R >> >> /Contents {stream_id} 0 R >>".encode())
        objetos.append(f"<< /Length {len(conteudo)} >>\nstream\n".encode() + conteudo + b"\nendstream")
    objetos[0] = b"<< /Type /Catalog /Pages 2 0 R >>"
    objetos[1] = f"<< /Type /Pages /Count {len(ids)} /Kids [{' '.join(str(i) + ' 0 R' for i in ids)}] >>".encode()
    saida = bytearray(b"%PDF-1.4\n")
    offsets = [0]
    for i, objeto in enumerate(objetos, 1):
        offsets.append(len(saida))
        saida.extend(f"{i} 0 obj\n".encode() + objeto + b"\nendobj\n")
    xref = len(saida)
    saida.extend(f"xref\n0 {len(offsets)}\n0000000000 65535 f \n".encode())
    for offset in offsets[1:]:
        saida.extend(f"{offset:010d} 00000 n \n".encode())
    saida.extend(f"trailer\n<< /Size {len(offsets)} /Root 1 0 R >>\nstartxref\n{xref}\n%%EOF\n".encode())
    return bytes(saida)


def linha(celulas):
    return tuple(" ".join(str(c).lower().split()) for c in celulas)


def comparar(casos, registros):
    esperado = {c["id"]: Counter(linha(r) for p in c["paginas"] for r in p) for c in casos}
    resultados = {}
    for registro in registros:
        chave = (registro["extrator"], registro["caso"])
        if chave in resultados or chave[1] not in esperado:
            raise ValueError("Caso duplicado ou desconhecido")
        resultados[chave] = registro
    metodos = sorted({m for m, _ in resultados})
    if len(metodos) < 2 or any((m, c) not in resultados for m in metodos for c in esperado):
        raise ValueError("Informe todos os casos para pelo menos dois extratores")
    relatorio = {}
    for metodo in metodos:
        acertos = total = referencias = 0
        latencias, custos = [], []
        for caso, referencia in esperado.items():
            registro = resultados[metodo, caso]
            obtido = Counter(linha(r) for r in registro["linhas"])
            acertos += sum((obtido & referencia).values())
            total += sum(obtido.values())
            referencias += sum(referencia.values())
            latencias.append(float(registro["latencia_ms"]))
            custos.append(registro.get("custo_estimado"))
        relatorio[metodo] = {"precisao_linhas": acertos / total if total else 0,
                             "recall_linhas": acertos / referencias if referencias else 0,
                             "latencia_media_ms": sum(latencias) / len(latencias),
                             "custo_estimado_total": sum(map(float, custos)) if all(c is not None for c in custos) else None}
    return relatorio


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--casos", type=Path, default=Path("avaliacoes/layout/casos.json"))
    comandos = parser.add_subparsers(dest="acao", required=True)
    comandos.add_parser("gerar").add_argument("diretorio", type=Path)
    comandos.add_parser("comparar").add_argument("resultados", type=Path)
    args = parser.parse_args()
    try:
        casos = json.loads(args.casos.read_text(encoding="utf-8"))
        if args.acao == "gerar":
            args.diretorio.mkdir(parents=True, exist_ok=True)
            for caso in casos:
                (args.diretorio / (caso["id"] + ".pdf")).write_bytes(pdf(caso["paginas"]))
        else:
            registros = [json.loads(l) for l in args.resultados.read_text(encoding="utf-8").splitlines() if l.strip()]
            print(json.dumps(comparar(casos, registros), indent=2, ensure_ascii=False))
    except (OSError, ValueError, KeyError, TypeError) as erro:
        parser.exit(1, f"Entrada inválida: {erro}\n")


if __name__ == "__main__":
    main()
