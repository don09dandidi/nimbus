# API CloudEStorage

Toate răspunsurile sunt JSON; erorile au forma `{"error": "mesaj"}`. Autentificarea se face prin cookie-ul
`session` (HttpOnly). Cererile care modifică starea și trimit header-ul `Origin` trebuie să vină de pe același origin.

## Cont și sesiuni

| Metodă | Cale | Corp | Note |
|---|---|---|---|
| POST | `/api/register` | `{username, password}` | 201; 400 parolă slabă/compromisă; 409 username folosit |
| POST | `/api/login` | `{username, password}` | 200 + cookie, **sau** `{twoFactorRequired, challenge}`; 401; 429 blocat |
| POST | `/api/login/2fa` | `{challenge, code}` | 200 + cookie; challenge valid 5 min, max 5 coduri |
| POST | `/api/logout` | – | revocă sesiunea în DB |
| POST | `/api/logout-all` | – | revocă toate sesiunile |
| GET | `/api/me` | – | `{id, username, twoFactorEnabled, storageUsed, storageLimit, ...}` |
| POST | `/api/change-password` | `{currentPassword, newPassword}` | închide celelalte sesiuni |
| GET | `/api/sessions` | – | sesiuni active (`current` marchează sesiunea curentă) |
| DELETE | `/api/sessions/{id}` | – | revocă o sesiune |
| POST | `/api/2fa/setup` | – | `{secret, otpauthUri}` (încă inactiv) |
| POST | `/api/2fa/enable` | `{code}` | activează după verificarea codului |
| POST | `/api/2fa/disable` | `{password, code}` | |

## Fișiere și foldere

| Metodă | Cale | Note |
|---|---|---|
| POST | `/api/files` | multipart: `file`, opțional `folderId`; 413 prea mare / cotă; 415 tip interzis |
| GET | `/api/files` | fișierele proprii vizibile |
| GET | `/api/files/{id}` | descărcare; `?inline=1` pentru previzualizare (doar tipuri sigure) |
| DELETE | `/api/files/{id}` | mută în coș (doar proprietarul) |
| PUT | `/api/files/{id}/move` | `{folderId}` (`null` = rădăcină) |
| PUT | `/api/files/{id}/rename` | `{name}` |
| POST | `/api/files/{id}/restore` | din coș |
| DELETE | `/api/files/{id}/permanent` | ștergere definitivă (disc + versiuni + partajări) |
| GET/POST | `/api/files/{id}/versions` | listă / încărcare versiune nouă (WRITE) |
| GET | `/api/files/{id}/versions/{n}` | descărcare versiune |
| POST | `/api/files/{id}/versions/{n}/restore` | doar proprietarul |
| GET/POST | `/api/files/{id}/comments` | `{text}` (1–2000 caractere) |
| GET | `/api/trash` | `{files, folders}` |
| GET | `/api/search?q=` | nume + conținutul fișierelor text ≤ 1 MB |
| GET/POST | `/api/folders` | `{name, parentId}` |
| PUT | `/api/folders/{id}/rename` | |
| DELETE | `/api/folders/{id}` | în coș (ascunde tot conținutul) |
| POST | `/api/folders/{id}/restore` | |
| DELETE | `/api/folders/{id}/permanent` | recursiv |

## Partajare

| Metodă | Cale | Note |
|---|---|---|
| POST | `/api/shares` | `{fileId, username, permission: READ\|WRITE}` |
| GET | `/api/shares/by-me`, `/api/shares/with-me` | |
| DELETE | `/api/shares/{id}` | proprietarul retrage / destinatarul renunță |
| POST | `/api/files/{id}/links` | `{expiresInHours (1–720), password?, permission}` → `{token, expiresAt}` |
| GET | `/api/links` | link-urile mele active |
| DELETE | `/api/links/{id}` | revocare |
| GET | `/api/public/links/{token}` | public: informații despre fișier |
| GET | `/api/public/links/{token}/download` | public, doar link-uri fără parolă |
| POST | `/api/public/links/{token}/download` | public, `{password}` |
| POST | `/api/public/links/{token}/upload` | public, multipart `file` + `password`; doar WRITE (versiune nouă) |

## Altele

| Metodă | Cale |
|---|---|
| GET | `/api/notifications`; POST `/api/notifications/read-all`, `/api/notifications/{id}/read` |
| GET | `/api/stats` |
| GET | `/health` |
