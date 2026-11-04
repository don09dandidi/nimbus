# Comenzi pentru demo

```bash
# 1. pornire locală (din rădăcina proiectului)
cd frontend && npm ci && npm run build && rm -rf ../backend/public && mkdir -p ../backend/public && cp -r dist/* ../backend/public/
cd ../backend && mvn clean package && COOKIE_SECURE=false java -jar target/cloudestorage.jar
# dacă portul e ocupat:  lsof -ti :7070 | xargs kill -9

# 2. test automat end-to-end (alt terminal, din rădăcina proiectului)
./scripts/smoke-test.sh

# 3. dovezi în baza de date
sqlite3 backend/data/cloudestorage.sqlite "SELECT username, substr(password_hash,1,20), two_factor_enabled FROM users;"
sqlite3 backend/data/cloudestorage.sqlite "SELECT id, original_filename, stored_filename FROM file_records;"
xxd backend/data/files/$(ls backend/data/files | head -1) | head -3     # conținut criptat, ilizibil

# 4. jurnalul de securitate
tail -n 20 backend/data/security.log

# 5. teste unitare (TOTP pe vectorii RFC 6238, validare fișiere, AES-GCM ...)
cd backend && mvn test

# 6. cluster
ssh home@100.85.237.18
wsl
sudo k3s kubectl get nodes
sudo k3s kubectl get pods -n cloudestorage
```

## Scenariu în browser (≈ 5 minute)

1. Creează cont cu `test1234` → refuzat (parolă compromisă); apoi cu o parolă bună.
2. Încarcă fișiere prin drag & drop; arată bara de progres; încearcă un `.exe` redenumit `.pdf` → refuzat.
3. Creează un folder, trage un fișier în el; deschide detaliile → previzualizare, versiune nouă, comentariu.
4. Partajează cu al doilea cont (READ) → notificare la destinatar; creează un link cu parolă și expirare 1 h,
   deschide-l într-o fereastră privată.
5. Setări → activează 2FA cu telefonul; deconectare; login cere codul.
6. 5 parole greșite → contul e blocat temporar (429); arată evenimentele în `security.log` / Wazuh.
7. Dashboard + temă întunecată.
