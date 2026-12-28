"""Avalia recuperação por documento a partir de resultados JSONL."""
import argparse
import json
from pathlib import Path
from decimal import Decimal, InvalidOperation


def avaliar(casos, k):
    if k < 1:
        raise ValueError("k deve ser maior que zero")
    recalls = []
    reciprocais = []
    numericos = []
    citacoes = []
    for caso in casos:
        relevantes = set(caso["relevantes"])
        if not relevantes:
            raise ValueError("Cada caso deve conter documentos relevantes")
        recuperados = list(dict.fromkeys(caso["recuperados"]))[:k]
        recalls.append(len(relevantes.intersection(recuperados)) / len(relevantes))
        reciprocais.append(next((1 / i for i, doc in enumerate(recuperados, 1)
                                if doc in relevantes), 0))
        if "valor_esperado" in caso:
            esperado = decimal_finito(caso["valor_esperado"])
            obtido = caso.get("valor_obtido")
            try:
                correto = obtido is not None and decimal_finito(obtido) == esperado
            except ValueError:
                correto = False
            numericos.append(correto)
        if "citacoes_esperadas" in caso:
            permitidas = set(caso["citacoes_esperadas"])
            if not permitidas:
                raise ValueError("Informe fontes permitidas para avaliar citações")
            obtidas = set(caso.get("citacoes_obtidas") or [])
            citacoes.append(bool(obtidas) and obtidas <= permitidas)

    if not recalls:
        raise ValueError("Informe ao menos um caso")
    resultado = {"casos": len(recalls), "k": k,
            "recall": sum(recalls) / len(recalls),
            "mrr": sum(reciprocais) / len(reciprocais)}
    if numericos:
        resultado.update(casos_numericos=len(numericos), precisao_numerica=sum(numericos) / len(numericos))
    if citacoes:
        resultado.update(casos_com_citacao=len(citacoes), citacoes_validas=sum(citacoes) / len(citacoes))
    return resultado


def decimal_finito(valor):
    try:
        numero = Decimal(str(valor))
    except (InvalidOperation, ValueError) as erro:
        raise ValueError("Valor numérico inválido; use ponto decimal") from erro
    if not numero.is_finite():
        raise ValueError("Valor numérico deve ser finito")
    return numero


def comparar_baseline(resultado, baseline, tolerancia):
    if tolerancia < 0 or not Decimal(str(tolerancia)).is_finite():
        raise ValueError("Tolerância inválida")
    if resultado["k"] != baseline["k"]:
        raise ValueError("O valor de k deve coincidir com a linha de base")
    metricas = ("recall", "mrr", "precisao_numerica", "citacoes_validas")
    regressoes = []
    for metrica in metricas:
        if metrica not in baseline:
            continue
        if metrica not in resultado:
            raise ValueError(f"Métrica ausente no resultado: {metrica}")
        if resultado[metrica] + tolerancia < baseline[metrica]:
            regressoes.append(metrica)
    return regressoes


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("arquivo", type=Path)
    parser.add_argument("--k", type=int, default=5)
    parser.add_argument("--baseline", type=Path, help="JSON de métricas de referência")
    parser.add_argument("--tolerancia", type=float, default=0.0)
    args = parser.parse_args()
    try:
        with args.arquivo.open(encoding="utf-8") as arquivo:
            casos = [json.loads(linha) for linha in arquivo if linha.strip()]
        print(json.dumps(avaliar(casos, args.k), ensure_ascii=False, indent=2))
    except (OSError, ValueError, KeyError, TypeError) as erro:
        parser.exit(1, f"Erro na entrada: {erro}\n")


if __name__ == "__main__":
    main()

