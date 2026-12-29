"""Resume respostas sintéticas do benchmark opt-in Gemini."""
import argparse
import json
import math
import statistics
from pathlib import Path


def resumir(linhas):
    if not linhas:
        raise ValueError("Benchmark vazio")
    tempos = sorted(l["ms"] for l in linhas)
    if any(not math.isfinite(t) or t < 0 for t in tempos):
        raise ValueError("Latência inválida")
    respondiveis = [l for l in linhas if l["deveriaResponder"]]
    recusas = [l for l in linhas if not l["deveriaResponder"]]
    if not respondiveis or not recusas:
        raise ValueError("Inclua casos respondíveis e sem resposta")
    uso_disponivel = all(l["tokensEntrada"] >= 0 and l["tokensSaidaERaciocinio"] >= 0
                         for l in linhas)
    custo_geracao = (sum(l["tokensEntrada"] * 1.65 + l["tokensSaidaERaciocinio"] * 9.90
                         for l in linhas) / 1_000_000) if uso_disponivel else None
    teto_embeddings = sum(l["bytesEmbedding"] * 0.15 for l in linhas) / 1_000_000
    return {
        "medicoes": len(linhas),
        "perguntas": len({l["pergunta"] for l in linhas}),
        "respondiveis": len(respondiveis),
        "sem_resposta": len(recusas),
        "fatos_presentes": sum(l["respondeu"] and l["fatosPresentes"] for l in respondiveis),
        "citacao_correta": sum(l["respondeu"] and l["citacaoCorreta"] for l in respondiveis),
        "fatos_e_citacao": sum(l["respondeu"] and l["fatosPresentes"] and l["citacaoCorreta"]
                               for l in respondiveis),
        "recusas_corretas": sum(not l["respondeu"] and not l["fontes"] for l in recusas),
        "p50_ms": statistics.median(tempos),
        "p95_ms": tempos[math.ceil(0.95 * len(tempos)) - 1],
        "tokens_entrada_geracao": sum(l["tokensEntrada"] for l in linhas) if uso_disponivel else None,
        "tokens_saida_e_raciocinio": sum(l["tokensSaidaERaciocinio"] for l in linhas) if uso_disponivel else None,
        "custo_geracao_usd_estimado": custo_geracao,
        "teto_estimado_embedding_consultas_usd": teto_embeddings,
        "custo_consultas_usd_estimado": custo_geracao + teto_embeddings if uso_disponivel else None,
        "custo_medio_por_consulta_usd_estimado": (custo_geracao + teto_embeddings) / len(linhas)
        if uso_disponivel else None,
    }


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("arquivo", type=Path)
    args = parser.parse_args()
    try:
        linhas = [json.loads(l) for l in args.arquivo.read_text(encoding="utf-8").splitlines() if l.strip()]
        print(json.dumps(resumir(linhas), ensure_ascii=False, indent=2, allow_nan=False))
    except (OSError, ValueError, KeyError, TypeError) as erro:
        parser.exit(1, f"Entrada inválida: {erro}\n")


if __name__ == "__main__":
    main()
