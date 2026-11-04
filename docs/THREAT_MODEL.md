# Threat model — CloudEStorage (etapa 3, punctul 15 din plan)

Metodă: STRIDE pe fluxurile principale. Scop: ce atacatori luăm în calcul, pe ce căi pot ataca,
ce măsuri există în cod și ce risc rămâne asumat.

## Active de protejat

1. Conținutul fișierelor utilizatorilor
2. Credențialele (parole, secrete 2FA, token-uri de sesiune, token-uri de link)
3. Metadatele (nume fișiere, cine cu cine partajează)
4. Cheia master AES (`data/master.key`)
5. Disponibilitatea serviciului

## Atacatori

| Atacator | Capacități presupuse |
|---|---|
| A1. Vizitator anonim pe internet / tailnet | Trimite cereri HTTP arbitrare, ghicește parole, are link-uri primite |
| A2. Utilizator autentificat rău-intenționat | Cont valid; încearcă să acceseze fișierele altora |
| A3. Site terț vizitat de victimă | Poate face browserul victimei să trimită cereri (CSRF), să încarce pagini în iframe |
| A4. Atacator cu acces la disc / backup | Fură discul sau o copie a volumului fără cheia master |
| A5. Atacator cu control total asupra serverului | Root pe nod — **în afara modelului** (vezi riscuri reziduale) |

## Fluxuri și amenințări (STRIDE)

| # | Amenințare | Atacator | Măsură implementată | Unde |
|---|---|---|---|---|
| S1 | Ghicirea parolei (brute-force / credential stuffing) | A1 | BCrypt; lockout 5 eșecuri/15 min per username + 30 per IP; listă de parole compromise; 2FA TOTP | `LoginRateLimiter`, `PasswordPolicy`, `TwoFactorService` |
| S2 | Enumerare utilizatori prin mesaje/timp de răspuns la login | A1 | Mesaj identic; BCrypt „dummy” pentru useri inexistenți | `BCryptAuthService.login` |
| S3 | Furtul cookie-ului de sesiune prin XSS | A1/A3 | `HttpOnly`; CSP `script-src 'self'`; React escapează output-ul; fișierele nu sunt servite inline ca HTML | `Main`, `Http.sendFile` |
| S4 | Furtul cookie-ului pe rețea | A1 | `Secure` + HTTPS (tailscale serve) + HSTS; tunel WireGuard | `AuthController`, `DEPLOY.md` |
| S5 | Sesiune furată folosită la nesfârșit | A1 | Token opac 256 biți, expirare 24 h, revocare în DB la logout, listă + revocare sesiuni, revocare la schimbarea parolei | `SessionService` |
| S6 | Replay al unui cod 2FA interceptat | A1 | Un pas TOTP acceptat o singură dată per utilizator; challenge 5 min / 5 încercări | `TwoFactorService`, `LoginChallengeService` |
| T1 | CSRF (acțiuni în numele victimei) | A3 | `SameSite=Strict` + verificarea header-ului `Origin` pe cereri non-GET | `Main` (filtru `before`) |
| T2 | Clickjacking | A3 | `X-Frame-Options: SAMEORIGIN`, `frame-ancestors 'self'` | `Main` |
| T3 | Modificarea fișierelor criptate pe disc | A4 | AES-GCM autentificat: orice bit modificat ⇒ decriptarea eșuează | `AesEncryptionService` |
| T4 | SQL injection | A1/A2 | Exclusiv `PreparedStatement` | `Db` |
| T5 | Path traversal prin nume de fișier | A2 | Numele original e doar metadată; pe disc nume UUID validat strict | `FileService.sanitizeFilename`, `LocalFileStorageService` |
| T6 | Header injection prin numele fișierului | A2 | `Content-Disposition` codificat RFC 5987 | `Http.contentDisposition` |
| R1 | Negarea acțiunilor / lipsă de urme | A2 | Jurnal de securitate JSON, trimis în Wazuh | `SecurityLogger`, `WAZUH.md` |
| I1 | Acces la fișierele altui utilizator (IDOR) | A2 | Verificare de acces la fiecare cerere; 404 (nu 403) când nu ai nicio legătură cu fișierul | `FileService.requireAccess` |
| I2 | Citirea fișierelor de pe un disc furat | A4 | Criptare AES-256-GCM la scriere; cheia master separată, `chmod 600` | `AesEncryptionService` |
| I3 | Dump al bazei de date | A4 | Parole BCrypt; secretele 2FA criptate cu cheia master; token-urile de link nu dau acces fără parolă (dacă e setată) | `TwoFactorService`, `ShareService` |
| I4 | Link-uri partajate care circulă prea mult | A1 | Expirare obligatorie (max 30 zile), parolă opțională BCrypt cu lockout, revocare, contor descărcări | `ShareService` |
| I5 | Fișier HTML/SVG încărcat care rulează script în originul aplicației | A2 | Inline doar pentru imagini raster, PDF și text (`text/plain`), cu CSP `sandbox`; restul doar ca descărcare `application/octet-stream` + `nosniff` | `Http.sendFile` |
| D1 | Umplerea discului | A2 | Limită 50 MB/fișier, cotă per utilizator, limită la mărimea cererii | `AppConfig`, `FileService.checkQuota` |
| D2 | Blocarea contului victimei prin eșecuri intenționate | A1 | Lockout temporar (15 min), nu permanent — compromis asumat | `LoginRateLimiter` |
| E1 | Încărcarea de executabile / malware deghizat | A2 | Verificare semnătură (PE/ELF/Mach-O/shebang), extensii blocate, extensie ↔ conținut | `FileTypeValidator` |
| E2 | Escaladare din container | A1 | Utilizator non-root, `readOnlyRootFilesystem`, `drop: ALL`, fără privilege escalation | `Dockerfile`, `k8s/03-deployment.yaml` |
| E3 | Dependințe vulnerabile | – | OWASP Dependency-Check + `npm audit` în CI (și săptămânal) | `.github/workflows/ci.yml` |

## Riscuri reziduale (asumate și documentate)

1. **Nu e zero-knowledge.** Cheia master stă pe server; A5 (root pe nod) poate decripta tot. Varianta
   zero-knowledge (cheie derivată din parolă, per utilizator) ar complica partajarea și recuperarea — amânată.
2. **Cheia master și datele stau pe același volum.** Un backup complet al volumului conține și cheia.
   Atenuare: backup-uri criptate/offline; ideal, cheia într-un Kubernetes Secret / KMS separat.
3. **Stare în memorie** (rate limiter, challenge-uri 2FA, anti-replay): se pierde la restart; acceptabil la o singură replică.
4. **Partajarea după username dezvăluie existența unui cont** (mesaj „utilizator inexistent”) — necesar pentru UX.
5. **Amprenta de dispozitiv = User-Agent**: ușor de falsificat; notificarea „dispozitiv nou” e un semnal, nu un control.
6. **Single point of failure** (SQLite + volum local, o replică) — vezi riscul 2 din planul de proiect.
7. **Tailscale ca perimetru**: un dispozitiv din tailnet compromis ajunge la serviciu; aplicația nu se bazează
   doar pe rețea (autentificare + 2FA la nivel de aplicație), dar expirarea sesiunilor Tailscale trebuie configurată separat.
