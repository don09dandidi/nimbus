# CloudEStorage

Aplicație de stocare cloud self-hosted (în spiritul Nextcloud), cu **securitatea datelor ca vector central**.
Proiect PBL — Strunga Daniel-Ioan, FAF-242, UTM FCIM.

- **Backend:** Java 17, Javalin 6, SQLite, arhitectură OOP pe straturi (Controller → Service → Repository → Model)
- **Frontend:** React 19 + TypeScript + Vite + Tailwind 4, servit de același backend (same-origin)
- **Infrastructură:** Docker multi-stage, Kubernetes (K3s pe HP EliteBook + Sony VAIO, rețea Tailscale)

## Funcționalități

| Securitate | Utilitate |
|---|---|
| Parole BCrypt + politică (lungime, complexitate, listă de parole compromise) | Foldere ierarhice, mutare prin drag & drop |
| Sesiuni opace, cookie `HttpOnly` + `Secure` + `SameSite=Strict`, expirare 24 h | Upload drag & drop din sistem, cu progres real |
| **2FA TOTP** (RFC 6238, QR generat local, secret criptat în DB, anti-replay) | Previzualizare imagini / PDF / text |
| **Rate limiting / lockout** la login, 2FA și parole de link (username + IP) | Sortare și filtrare după tip |
| Fișiere criptate **AES-256-GCM** înainte de a atinge discul (IV unic per fișier) | Coș de gunoi (restaurare / ștergere definitivă) |
| Validarea **tipului real** al fișierului (semnătură, nu extensie), blocare executabile | Căutare în nume **și în conținutul** fișierelor text |
| Control de acces pe fiecare fișier (proprietar / READ / WRITE) | **Versionare** (istoric, descărcare și restaurare versiuni) |
| Partajare către utilizatori + **link-uri cu expirare, parolă opțională, READ/WRITE** | Comentarii pe fișiere |
| Notificare la **login de pe dispozitiv nou**; listă și revocare sesiuni active | Notificări (partajări, comentarii, spațiu aproape plin) |
| Revocare toate sesiunile; la schimbarea parolei celelalte sesiuni sunt închise | Dashboard cu statistici reale (grafice) |
| Protecție CSRF (verificare `Origin`), CSP, `X-Frame-Options`, `nosniff`, HSTS | Temă dark/light, PWA instalabilă |
| **Jurnal de securitate JSON** (`data/security.log`) pentru Wazuh SIEM | Client de sincronizare folder local (`tools/cloudsync.py`) |
| Audit automat de dependențe (OWASP Dependency-Check + `npm audit`, în CI) | Cotă de stocare per utilizator |
| Container non-root, sistem de fișiere read-only, capabilități eliminate | |

Detalii: [docs/PLAN-STATUS.md](docs/PLAN-STATUS.md) (planul inițial ↔ implementare),
[docs/THREAT_MODEL.md](docs/THREAT_MODEL.md), [docs/API.md](docs/API.md), [docs/WAZUH.md](docs/WAZUH.md).

## Pornire locală (macOS / Linux)

Cerințe: Java 17+, Maven 3.9+, Node 20+.

```bash
# 1. frontend -> build static servit de backend
cd frontend
npm ci
npm run build
rm -rf ../backend/public && mkdir -p ../backend/public && cp -r dist/* ../backend/public/

# 2. backend (rulează și testele unitare)
cd ../backend
mvn clean package
COOKIE_SECURE=false java -jar target/cloudestorage.jar
```

Deschide **http://localhost:7070** (nu portul vite). `COOKIE_SECURE=false` e necesar doar pe `http`;
în producție accesul e prin HTTPS (vezi [DEPLOY.md](DEPLOY.md)).

Datele de rulare stau în `backend/data/` (baza SQLite, `master.key`, fișierele criptate, `security.log`)
și **nu se comit niciodată** (vezi `.gitignore`). Pierderea `master.key` = fișierele nu mai pot fi decriptate.

Test end-to-end al API-ului (cu serverul pornit): `./scripts/smoke-test.sh`

Dezvoltare frontend cu hot-reload: `cd frontend && npm run dev` → http://localhost:8443 (vite face proxy pentru `/api` către 7070).

## Structură

```
backend/src/main/java/com/cloudestorage/
  Main.java          asamblare dependențe, filtre de securitate, pornire server
  controller/        rute HTTP (Auth, File, Share, Account)
  service/           logică: autentificare, 2FA, criptare, fișiere, partajare, rate limiting, jurnal
  repository/        acces SQLite (doar PreparedStatement)
  model/             User, FileRecord, Folder, FileVersion, Share, ShareLink, Session, Comment, Notification
backend/src/test/    teste JUnit (TOTP pe vectori RFC 6238, validare fișiere, politică parole, AES-GCM...)
frontend/src/        pagini React, apiClient, context
k8s/                 manifeste K3s
scripts/             smoke-test.sh
tools/               cloudsync.py
docs/                documentație
```

## Limitări cunoscute (asumate)

- Criptarea folosește o **cheie master pe server** (`data/master.key`), nu e zero-knowledge: protejează
  împotriva furtului discului / backup-urilor, nu împotriva unui atacator cu control complet asupra serverului.
- SQLite + stocare locală ⇒ o singură replică (vezi `k8s/03-deployment.yaml`).
- Starea rate limiter-ului și a challenge-urilor 2FA e în memorie (se resetează la repornire).
- Fără recuperare parolă prin email (nu există infrastructură de email).
