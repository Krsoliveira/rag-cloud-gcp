"""Resume medições locais das três estratégias de busca."""
import argparse
import json
import math
import statistics
from pathlib import Path

from avaliar_recuperacao import avaliar

ESTRATEGIAS = ("lexical", "vetorial", "hibrida")


def resumir(casos, k=5):
    if not casos or k < 1:
        raise ValueError("Informe casos e k positivo")
    resumo = {}
    for estrategia in ESTRATEGIAS:
        tempos = []
        for caso in casos:
            medidas = caso["medidas"][estrategia]
            if not medidas:
                raise ValueError(f"Sem medições para {estrategia}")
            for medida in medidas:
                tempo = float(medida["ms"])
                if not math.isfinite(tempo) or tempo < 0:
                    raise ValueError("Latência inválida")
                tempos.append(tempo)
        # Cada pergunta tem o mesmo peso, mesmo com números diferentes de repetições.
        por_pergunta = [
            avaliar([{"relevantes": caso["relevantes"], "recuperados": m["documentos"]}
                     for m in caso["medidas"][estrategia]], k)
            for caso in casos
        ]
        ordenados = sorted(tempos)
        resumo[estrategia] = {
            "perguntas": len(casos), "medicoes": len(tempos),
            "recall_at_k": statistics.mean(r["recall"] for r in por_pergunta),
            "mrr_at_k": statistics.mean(r["mrr"] for r in por_pergunta),
            "p50_ms": statistics.median(ordenados),
            "p95_ms": ordenados[math.ceil(0.95 * len(ordenados)) - 1],
        }
    return {"k": k, "estrategias": resumo}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("arquivo", type=Path)
    parser.add_argument("--k", type=int, default=5)
    args = parser.parse_args()
    try:
        casos = [json.loads(linha) for linha in args.arquivo.read_text(
            encoding="utf-8").splitlines() if linha.strip()]
        print(json.dumps(resumir(casos, args.k), ensure_ascii=False, indent=2, allow_nan=False))
    except (OSError, ValueError, TypeError, KeyError) as erro:
        parser.exit(1, f"Entrada inválida: {erro}\n")


if __name__ == "__main__":
    main()
