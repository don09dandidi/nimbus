# Planul de proiect ↔ implementare

Referință: `CloudEStorage-Plan-Proiect.md`. ✅ implementat · 🟡 implementat parțial (limitarea e explicată)

## Securitate

| # | Funcționalitate (plan) | Stare | Implementare |
|---|---|---|---|
| 1 | Înregistrare & login, parole BCrypt | ✅ | `BCryptAuthService`, `PasswordPolicy` |
| 2 | Cookie de sesiune `HttpOnly`, `Secure`, `SameSite=Strict` | ✅ | `AuthController.setSessionCookie` |
| 3 | Upload criptat AES înainte de disc | ✅ | `AesEncryptionService` (AES-256-GCM, IV unic) |
| 4 | Download decriptat doar pentru cine are acces | ✅ | `FileService.requireAccess` |
| 5 | Validare tip real + limită dimensiune | ✅ | `FileTypeValidator`, `MAX_UPLOAD_MB`, cotă |
| 6 | Server HTTP + rutare | ✅ | Javalin, 4 controllere |
| 7 | 2FA / TOTP obligatoriu la login (dacă e activat) | ✅ | `TotpService` (RFC 6238), `TwoFactorService`, pași în UI |
| 8 | Rate limiting / lockout | ✅ | `LoginRateLimiter` (username, IP, parole de link, schimbare parolă) |
| 9 | Verificare parole compromise | 🟡 | listă offline de ~300 parole frecvente; nu interoghează HaveIBeenPwned (parola nu părăsește serverul) |
| 10 | Notificare login de pe dispozitiv nou | ✅ | `DeviceService` + notificare + eveniment în jurnal |
| 11 | Revocare sesiuni active | ✅ | listă sesiuni, revocare individuală, „deconectează-te peste tot” |
| 12 | Partajare cu control de acces (expirare, parolă, read/write) | ✅ | `ShareService`: către utilizatori + link-uri publice |
| 13 | Logging de securitate spre SIEM propriu | ✅ | `SecurityLogger` (JSON) + reguli Wazuh în `docs/WAZUH.md` |
| 14 | Audit de dependințe | ✅ | OWASP Dependency-Check (`-Psecurity-audit`) + `npm audit` în CI |
| 15 | Threat model | ✅ | `docs/THREAT_MODEL.md` |

## Utilitate

| # | Funcționalitate (plan) | Stare | Implementare |
|---|---|---|---|
| 16 | Preview imagini, PDF, text | ✅ | `FileDetails` + `?inline=1` (doar tipuri sigure) |
| 17 | Drag & drop upload | ✅ | `MyFiles` (din sistemul de operare) + mutare în foldere |
| 18 | Progress bar upload | ✅ | progres real din `XMLHttpRequest.upload` |
| 19 | Sortare / filtrare | ✅ | nume / dimensiune / dată; filtre după tip |
| 20 | Coș de gunoi | ✅ | restaurare, ștergere definitivă (inclusiv de pe disc) |
| 21 | Căutare în nume/conținut | 🟡 | nume + conținut pentru fișiere text ≤ 1 MB (conținutul e criptat, deci nu există index full-text) |
| 22 | Versionare | ✅ | istoric, descărcare și restaurare versiuni, încărcare versiune prin link WRITE |
| 23 | Foldere ierarhice | ✅ | `FolderService` (coșul unui folder ascunde tot conținutul) |
| 24 | Notificări | ✅ | partajare, comentarii, versiuni noi, spațiu ≥ 90%, dispozitiv nou |
| 25 | Dashboard cu statistici | ✅ | `/api/stats` + grafice recharts |
| 26 | Sincronizare tip client desktop | 🟡 | `tools/cloudsync.py`: un sens (local → server), fără subfoldere |
| 27 | Comentarii pe fișiere | ✅ | |
| 28 | PWA | 🟡 | manifest + service worker (instalabilă; fără mod offline pentru date) |
| 29 | Temă dark/light | ✅ | comutator în antet și în Setări |
