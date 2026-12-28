"""Compara a ordem RRF observada com um reordenador lexical experimental."""
import argparse
import json
import re
import time
import unicodedata
from pathlib import Path

from avaliar_recuperacao import avaliar

IGNORADAS = {"a", "o", "as", "os", "de", "da", "do", "das", "dos", "e", "em", "um", "uma"}


def termos(texto):
    normalizado = unicodedata.normalize("NFKD", texto.lower())
    simples = "".join(c for c in normalizado if not unicodedata.combining(c))
    return set(re.findall(r"[a-z0-9]+", simples)) - IGNORADAS


def reordenar(pergunta, candidatos):
    consulta = termos(pergunta)
    # O sort estável preserva a ordem RRF quando a cobertura lexical empata.
    return sorted(candidatos, key=lambda c: len(consulta & termos(c["texto"])), reverse=True)


def comparar(casos, k):
    base, alternativa, tempos = [], [], []
    for caso in casos:
        candidatos = caso["candidatos"]
        inicio = time.perf_counter_ns()
        ordenados = reordenar(caso["pergunta"], candidatos)
        tempos.append((time.perf_counter_ns() - inicio) / 1_000_000)
        for destino, lista in ((base, candidatos), (alternativa, ordenados)):
            destino.append({"relevantes": caso["relevantes"],
                            "recuperados": [c["id"] for c in lista]})
    return {"rrf": avaliar(base, k), "lexical": avaliar(alternativa, k),
            "latencia_media_reordenacao_ms": sum(tempos) / len(tempos),
            "chamadas_modelo_adicionais": 0}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("arquivo", type=Path)
    parser.add_argument("--k", type=int, default=5)
    args = parser.parse_args()
    try:
        casos = [json.loads(l) for l in args.arquivo.read_text(encoding="utf-8").splitlines() if l.strip()]
        print(json.dumps(comparar(casos, args.k), ensure_ascii=False, indent=2))
    except (OSError, ValueError, KeyError, TypeError) as erro:
        parser.exit(1, f"Entrada inválida: {erro}\n")


if __name__ == "__main__":
    main()
