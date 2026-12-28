"""Verificações autenticadas em uma instância local e descartável da API."""
import argparse
import json
import time
import uuid
from urllib.parse import urlparse
from http.client import HTTPConnection


def requisitar(base, caminho, metodo="GET", dados=None, token=None, headers=None):
    cabecalhos = dict(headers or {})
    if isinstance(dados, dict):
        dados = json.dumps(dados).encode()
        cabecalhos["Content-Type"] = "application/json"
    if token:
        cabecalhos["Authorization"] = "Bearer " + token
    origem = urlparse(base)
    if (origem.scheme != "http" or origem.hostname != "127.0.0.1"
            or not origem.port or origem.username or origem.password):
        raise ValueError("A API de teste deve estar em 127.0.0.1 com porta explícita.")
    conexao = HTTPConnection("127.0.0.1", origem.port, timeout=20)
    try:
        conexao.request(metodo, caminho, body=dados, headers=cabecalhos)
        resposta = conexao.getresponse()
        return resposta.status, resposta.headers, resposta.read()
    finally:
        conexao.close()


def exigir(condicao, mensagem):
    if not condicao:
        raise AssertionError(mensagem)


def registrar(base):
    identificador = uuid.uuid4().hex
    status, _, corpo = requisitar(base, "/api/v1/auth/registrar", "POST", {
        "email": identificador + "@exemplo.test",
        "nome": "Usuário de teste",
        "senha": uuid.uuid4().hex + "Aa1!",
    })
    exigir(status == 201, "Falha no cadastro de teste")
    return json.loads(corpo)["accessToken"]


def enviar_documento(base, token, marcador):
    boundary = "Boundary" + uuid.uuid4().hex
    corpo = (
        f"--{boundary}\r\n"
        'Content-Disposition: form-data; name="arquivo"; filename="teste.txt"\r\n'
        "Content-Type: text/plain\r\n\r\n"
        f"Documento de teste {marcador} com informações para indexação.\r\n"
        f"--{boundary}--\r\n"
    ).encode()
    status, _, resposta = requisitar(base, "/api/v1/documentos", "POST", corpo, token, {
        "Content-Type": "multipart/form-data; boundary=" + boundary,
    })
    exigir(status == 202, f"Falha no upload de teste (HTTP {status})")
    return json.loads(resposta)["id"]


def executar(base):
    status, _, _ = requisitar(base, "/api/v1/documentos")
    exigir(status == 401, "Documentos acessíveis sem autenticação")
    status, _, _ = requisitar(base, "/api/v1/documentos", token="token-invalido")
    exigir(status == 401, "Token inválido aceito")
    status, headers, _ = requisitar(base, "/api/v1/documentos", "OPTIONS", headers={
        "Origin": "https://origem-nao-autorizada.example",
        "Access-Control-Request-Method": "GET",
    })
    exigir(status in (401, 403) and not headers.get("Access-Control-Allow-Origin"),
           "Origem externa autorizada indevidamente")

    dono, outro = registrar(base), registrar(base)
    for caminho in ("/api/v1/documentos/id-invalido", "/api/v1/documentos?pagina=abc"):
        status, _, _ = requisitar(base, caminho, token=dono)
        exigir(status == 400, "Parâmetro inválido não retornou HTTP 400")
    status, _, _ = requisitar(base, "/api/v1/documentos?categoria=%00", token=dono)
    exigir(status in (400, 422), "Categoria inválida chegou ao banco")
    status, _, _ = requisitar(base, "/api/v1/busca", "POST", {"pergunta": "teste" + chr(0)}, dono)
    exigir(status in (400, 422), "Texto inválido chegou ao banco")
    status, _, _ = requisitar(base, "/api/v1/chat", "POST", b"{", dono,
                              {"Content-Type": "application/json"})
    exigir(status == 400, "JSON inválido não retornou HTTP 400")
    status, _, _ = requisitar(base, "/api/v1/internal/ingestao/processar", "POST",
                              {}, token=dono)
    exigir(status in (401, 403), "JWT de usuário aceito no worker")
    marcador = "SEGREDO_TESTE_" + uuid.uuid4().hex
    documento = enviar_documento(base, dono, marcador)
    caminho = "/api/v1/documentos/" + documento
    for _ in range(45):
        status, _, corpo = requisitar(base, caminho, token=dono)
        exigir(status == 200, "Documento indisponível para o dono")
        situacao = json.loads(corpo)["status"]
        if situacao == "INDEXADO":
            break
        exigir(situacao != "ERRO", "Ingestão de teste falhou")
        time.sleep(2)
    else:
        raise AssertionError("Tempo limite de indexação")

    for sufixo in ("", "/chunks"):
        status, _, _ = requisitar(base, caminho + sufixo, token=outro)
        exigir(status == 404, "Acesso cruzado a documento ou trechos")
    status, _, corpo = requisitar(base, "/api/v1/busca", "POST",
                                   {"pergunta": marcador, "topK": 5}, outro)
    exigir(status == 200 and marcador.encode() not in corpo, "Busca expôs dados de outro usuário")
    status, _, _ = requisitar(base, caminho, "DELETE", token=outro)
    exigir(status == 404, "Exclusão cruzada permitida")
    status, _, _ = requisitar(base, caminho, "DELETE", token=dono)
    exigir(status == 204, "Falha ao remover documento de teste")
    print("Verificações de segurança da API concluídas.")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--url", default="http://127.0.0.1:8080")
    parser.add_argument("--token-zap", action="store_true", help="Cria usuário efêmero para o ZAP")
    args = parser.parse_args()
    url = urlparse(args.url)
    if url.scheme != "http" or url.hostname != "127.0.0.1" or not url.port or url.path not in ("", "/"):
        parser.error("Use apenas HTTP em 127.0.0.1 com porta explícita.")
    if args.token_zap:
        print(registrar(args.url.rstrip("/")))
    else:
        executar(args.url.rstrip("/"))


if __name__ == "__main__":
    main()

