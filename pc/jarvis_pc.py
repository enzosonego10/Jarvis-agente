"""Jarvis PC - recebe comandos do celular pelo Wi-Fi e executa no computador.
Uso: python jarvis_pc.py
Na primeira vez ele mostra o IP e o código para colocar no app do celular."""
import json
import os
import secrets
import socket
import subprocess
import sys
import webbrowser
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

PORTA = 8765
PASTA = os.path.dirname(os.path.abspath(__file__))
ARQ_TOKEN = os.path.join(PASTA, "jarvis_codigo.txt")


def carregar_token():
    if os.path.exists(ARQ_TOKEN):
        with open(ARQ_TOKEN, encoding="utf-8") as f:
            return f.read().strip()
    token = secrets.token_hex(4)
    with open(ARQ_TOKEN, "w", encoding="utf-8") as f:
        f.write(token)
    return token


def ip_local():
    s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    try:
        s.connect(("8.8.8.8", 80))
        return s.getsockname()[0]
    except OSError:
        return "127.0.0.1"
    finally:
        s.close()


def abrir_app(nome):
    if not nome:
        return
    if sys.platform.startswith("win"):
        subprocess.Popen(f'start "" "{nome}"', shell=True)
    elif sys.platform == "darwin":
        subprocess.Popen(["open", "-a", nome])
    else:
        subprocess.Popen([nome])


def bloquear():
    if sys.platform.startswith("win"):
        subprocess.Popen("rundll32.exe user32.dll,LockWorkStation", shell=True)
    elif sys.platform == "darwin":
        subprocess.Popen(["pmset", "displaysleepnow"])
    else:
        subprocess.Popen(["loginctl", "lock-session"])


def executar(cmd):
    tipo = cmd.get("tipo")
    if tipo == "pc_abrir_app":
        abrir_app(cmd.get("nome", ""))
    elif tipo == "pc_abrir_site":
        url = cmd.get("url", "")
        if url.startswith(("http://", "https://")):
            webbrowser.open(url)
    elif tipo == "pc_comando":
        subprocess.Popen(cmd.get("comando", ""), shell=True)
    elif tipo == "pc_bloquear":
        bloquear()
    else:
        return False
    return True


TOKEN = carregar_token()


class Handler(BaseHTTPRequestHandler):
    def _responder(self, codigo, texto):
        dados = texto.encode("utf-8")
        self.send_response(codigo)
        self.send_header("Content-Type", "text/plain; charset=utf-8")
        self.send_header("Content-Length", str(len(dados)))
        self.end_headers()
        self.wfile.write(dados)

    def _autorizado(self):
        return self.headers.get("X-Token", "") == TOKEN

    def do_GET(self):
        if self.path != "/ping":
            return self._responder(404, "nao encontrado")
        if not self._autorizado():
            return self._responder(401, "codigo invalido")
        self._responder(200, "Jarvis PC online")

    def do_POST(self):
        if self.path != "/cmd":
            return self._responder(404, "nao encontrado")
        if not self._autorizado():
            return self._responder(401, "codigo invalido")
        try:
            tamanho = int(self.headers.get("Content-Length", 0))
            cmd = json.loads(self.rfile.read(tamanho).decode("utf-8"))
            ok = executar(cmd)
            print("comando:", cmd, "->", "ok" if ok else "ignorado")
            self._responder(200 if ok else 400, "ok" if ok else "comando desconhecido")
        except Exception as e:
            self._responder(500, f"erro: {e}")

    def log_message(self, *args):
        pass


if __name__ == "__main__":
    print("=" * 44)
    print(" JARVIS PC online")
    print(f" IP do computador : {ip_local()}")
    print(f" Código           : {TOKEN}")
    print(" Coloque os dois no app do celular.")
    print(" Para fechar: Ctrl+C")
    print("=" * 44)
    ThreadingHTTPServer(("0.0.0.0", PORTA), Handler).serve_forever()
