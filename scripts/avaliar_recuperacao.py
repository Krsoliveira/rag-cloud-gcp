"""Avalia recuperação por documento a partir de resultados JSONL."""
import argparse
import json
from pathlib import Path


def avaliar(casos, k):
    if k < 1:
        raise ValueError("k deve ser maior que zero")
    recalls = []
    reciprocais = []
    for caso in casos:
        relevantes = set(caso["relevantes"])
        if not relevantes:
            raise ValueError("Cada caso deve conter documentos relevantes")
        recuperados = list(dict.fromkeys(caso["recuperados"]))[:k]
        recalls.append(len(relevantes.intersection(recuperados)) / len(relevantes))
        reciprocais.append(next((1 / i for i, doc in enumerate(recuperados, 1)
                                if doc in relevantes), 0))
    if not recalls:
        raise ValueError("Informe ao menos um caso")
    return {"casos": len(recalls), "k": k,
            "recall": sum(recalls) / len(recalls),
            "mrr": sum(reciprocais) / len(reciprocais)}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("arquivo", type=Path)
    parser.add_argument("--k", type=int, default=5)
    args = parser.parse_args()
    try:
        with args.arquivo.open(encoding="utf-8") as arquivo:
            casos = [json.loads(linha) for linha in arquivo if linha.strip()]
        print(json.dumps(avaliar(casos, args.k), ensure_ascii=False, indent=2))
    except (OSError, ValueError, KeyError, TypeError) as erro:
        parser.exit(1, f"Erro na entrada: {erro}\n")


if __name__ == "__main__":
    main()

