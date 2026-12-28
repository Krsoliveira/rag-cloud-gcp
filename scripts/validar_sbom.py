"""Valida os campos mínimos e a compatibilidade das SBOMs CycloneDX."""
import json
import sys
from pathlib import Path


def validar(caminho):
    with Path(caminho).open(encoding="utf-8") as arquivo:
        dados = json.load(arquivo)
    if dados.get("bomFormat") != "CycloneDX":
        raise ValueError(f"{caminho}: formato diferente de CycloneDX")
    if dados.get("specVersion") not in {"1.5", "1.6"}:
        raise ValueError(f"{caminho}: versão incompatível com a política 1.5/1.6")
    if not isinstance(dados.get("components"), list) or not dados["components"]:
        raise ValueError(f"{caminho}: lista de componentes vazia")


def main():
    if len(sys.argv) < 2:
        raise SystemExit("Informe ao menos uma SBOM.")
    try:
        for caminho in sys.argv[1:]:
            validar(caminho)
    except (OSError, ValueError) as erro:
        raise SystemExit(str(erro)) from erro


if __name__ == "__main__":
    main()
