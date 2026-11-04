#!/usr/bin/env python3
"""
cloudsync — client minimal de sincronizare (folder local -> CloudEStorage).

Urmărește un folder local și încarcă automat fișierele noi; un fișier modificat
devine o VERSIUNE NOUĂ a aceluiași fișier de pe server (istoricul se păstrează).
Doar biblioteca standard Python; parola nu e salvată nicăieri (se cere la pornire).

  python3 tools/cloudsync.py --server https://hp.tail1234.ts.net --user daniel --folder ~/CloudSync

Limitări (prototip, etapa 3 din plan): sincronizare într-un singur sens (local -> server),
fără subfoldere, fără ștergeri propagate.
"""
import argparse, getpass, http.cookiejar, json, mimetypes, os, sys, time, urllib.request, uuid

STATE_FILE = ".cloudsync-state.json"


class Client:
    def __init__(self, server):
        self.server = server.rstrip("/")
        self.jar = http.cookiejar.CookieJar()
        self.opener = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(self.jar))

    def _call(self, method, path, body=None, headers=None):
        req = urllib.request.Request(self.server + path, data=body, method=method, headers=headers or {})
        try:
            with self.opener.open(req, timeout=120) as r:
                return json.loads(r.read() or b"null")
        except urllib.error.HTTPError as e:
            try:
                msg = json.loads(e.read()).get("error")
            except Exception:
                msg = e.reason
            raise RuntimeError(f"{e.code}: {msg}") from None

    def json(self, method, path, payload=None):
        body = None if payload is None else json.dumps(payload).encode()
        return self._call(method, path, body, {"Content-Type": "application/json"})

    def upload(self, path, local_file, fields=None):
        boundary = uuid.uuid4().hex
        parts = []
        for k, v in (fields or {}).items():
            parts.append(f'--{boundary}\r\nContent-Disposition: form-data; name="{k}"\r\n\r\n{v}\r\n'.encode())
        name = os.path.basename(local_file)
        ctype = mimetypes.guess_type(name)[0] or "application/octet-stream"
        with open(local_file, "rb") as f:
            data = f.read()
        parts.append((f'--{boundary}\r\nContent-Disposition: form-data; name="file"; filename="{name}"\r\n'
                      f"Content-Type: {ctype}\r\n\r\n").encode() + data + b"\r\n")
        parts.append(f"--{boundary}--\r\n".encode())
        return self._call("POST", path, b"".join(parts), {"Content-Type": f"multipart/form-data; boundary={boundary}"})

    def login(self, user, password):
        r = self.json("POST", "/api/login", {"username": user, "password": password})
        if r and r.get("twoFactorRequired"):
            code = input("Cod 2FA: ").strip()
            self.json("POST", "/api/login/2fa", {"challenge": r["challenge"], "code": code})


def ensure_folder(client, name):
    for f in client.json("GET", "/api/folders"):
        if f["name"] == name and f["parentId"] is None:
            return f["id"]
    return client.json("POST", "/api/folders", {"name": name, "parentId": None})["id"]


def main():
    ap = argparse.ArgumentParser(description="Sincronizare folder local -> CloudEStorage")
    ap.add_argument("--server", required=True)
    ap.add_argument("--user", required=True)
    ap.add_argument("--folder", required=True, help="folderul local urmărit")
    ap.add_argument("--remote", default="Sincronizat", help="folderul de pe server")
    ap.add_argument("--interval", type=int, default=10, help="secunde între verificări")
    args = ap.parse_args()

    local = os.path.abspath(os.path.expanduser(args.folder))
    os.makedirs(local, exist_ok=True)
    state_path = os.path.join(local, STATE_FILE)
    state = json.load(open(state_path)) if os.path.exists(state_path) else {}

    client = Client(args.server)
    client.login(args.user, getpass.getpass(f"Parola pentru {args.user}: "))
    folder_id = ensure_folder(client, args.remote)
    print(f"Sincronizez {local} -> „{args.remote}” (Ctrl+C pentru oprire)")

    while True:
        try:
            for name in sorted(os.listdir(local)):
                path = os.path.join(local, name)
                if name.startswith(".") or not os.path.isfile(path):
                    continue
                st = os.stat(path)
                sig = f"{st.st_mtime_ns}:{st.st_size}"
                known = state.get(name)
                if known and known["sig"] == sig:
                    continue
                try:
                    if known:
                        r = client.upload(f"/api/files/{known['id']}/versions", path)
                        print(f"  ↑ {name} (versiunea {r['version']})")
                        state[name] = {"id": known["id"], "sig": sig}
                    else:
                        r = client.upload("/api/files", path, {"folderId": folder_id})
                        print(f"  ↑ {name} (nou)")
                        state[name] = {"id": r["id"], "sig": sig}
                except RuntimeError as e:
                    print(f"  ! {name}: {e}", file=sys.stderr)
                    if str(e).startswith("404") and known:
                        state.pop(name, None)  # fișierul a fost șters de pe server: îl reîncărcăm data viitoare
            with open(state_path, "w") as f:
                json.dump(state, f)
            time.sleep(args.interval)
        except KeyboardInterrupt:
            print("\nOprit.")
            return


if __name__ == "__main__":
    main()
