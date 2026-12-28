"""Resume erros do backend efêmero sem registrar entradas ou mensagens de exceção."""
from collections import Counter
import json
import re
import sys

CLASSE = re.compile(r"^(?:Caused by: )?([a-zA-Z_$][\w.$]*(?:Exception|Error))(?::|$)")
ROTA = re.compile(r"uri=(/api/v1/(?:chat|busca|documentos|conversas|auth)(?:/[^ ?]*)?)(?: |$)")


def resumir(linhas):
    contagem = Counter()
    for linha in linhas:
        try:
            evento = json.loads(linha)
        except (ValueError, TypeError):
            continue
        if not isinstance(evento, dict) or not evento.get("logger_name", "").endswith("GlobalExceptionHandler"):
            continue
        mensagem = evento.get("message", "")
        rota = ROTA.search(mensagem)
        if not rota:
            continue
        # Mantém apenas o recurso conhecido, descartando IDs e parâmetros.
        recurso = "/".join(rota.group(1).split("/")[:4])
        pilha = evento.get("stack_trace", "").splitlines()
        classes = [m.group(1) for linha in pilha if (m := CLASSE.match(linha))]
        causa = classes[-1] if classes else "desconhecida"
        contagem[recurso, causa] += 1
    return contagem


if __name__ == "__main__":
    for (rota, causa), quantidade in sorted(resumir(sys.stdin).items()):
        print(f"{rota}: {causa} ({quantidade})")
