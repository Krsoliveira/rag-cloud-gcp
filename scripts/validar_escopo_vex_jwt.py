"""Exige revisão do VEX quando novos usos de JJWT forem introduzidos."""
from pathlib import Path

raiz = Path("backend/src/main/java")
adaptador = raiz / "io/github/krsoliveira/rag/infrastructure/security/JwtTokenAdapter.java"
usos = {
    arquivo for arquivo in raiz.rglob("*.java")
    if "io.jsonwebtoken" in arquivo.read_text(encoding="utf-8")
    or "Jwts." in arquivo.read_text(encoding="utf-8")
}
if usos != {adaptador}:
    raise SystemExit("Escopo JJWT alterado. Revise o VEX antes de continuar.")
