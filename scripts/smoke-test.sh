#!/usr/bin/env bash
# Test end-to-end al API-ului Nimbus (rulează pe un server pornit).
#   ./scripts/smoke-test.sh                     # implicit http://localhost:7070
#   ./scripts/smoke-test.sh https://hp.tail1234.ts.net
# Pentru http local, serverul trebuie pornit cu COOKIE_SECURE=false.
set -u
BASE="${1:-http://localhost:7070}"
TMP="$(mktemp -d)"; trap 'rm -rf "$TMP"' EXIT
A="$TMP/a.cookies"; B="$TMP/b.cookies"
U1="demo$RANDOM"; U2="coleg$RANDOM"; PW="Nor-Albastru7"
pass=0; fail=0

check() { # check <descriere> <status-așteptat> <status-primit>
  if [ "$2" = "$3" ]; then echo "  OK   $1 ($3)"; pass=$((pass+1)); else echo "  FAIL $1 (așteptat $2, primit $3)"; fail=$((fail+1)); fi
}
req() { # req <cookiejar> <metodă> <cale> [args curl...] -> scrie corpul în $TMP/body, întoarce statusul
  local jar="$1" m="$2" p="$3"; shift 3
  curl -s -o "$TMP/body" -w "%{http_code}" -b "$jar" -c "$jar" -X "$m" "$BASE$p" "$@"
}
json() { local j="$1" m="$2" p="$3" d="$4"; shift 4; req "$j" "$m" "$p" -H "Content-Type: application/json" -d "$d" "$@"; }
id_of() { sed -n 's/^{"id":\([0-9]*\).*/\1/p' "$TMP/body"; }

echo "== Nimbus smoke test pe $BASE"
check "health" 200 "$(curl -s -o /dev/null -w '%{http_code}' "$BASE/health")"

echo "-- conturi și politica de parole"
check "parolă compromisă refuzată" 400 "$(json $A POST /api/register "{\"username\":\"$U1\",\"password\":\"test1234\"}")"
check "înregistrare $U1" 201 "$(json $A POST /api/register "{\"username\":\"$U1\",\"password\":\"$PW\"}")"
check "username duplicat" 409 "$(json $A POST /api/register "{\"username\":\"$U1\",\"password\":\"$PW\"}")"
check "înregistrare $U2" 201 "$(json $B POST /api/register "{\"username\":\"$U2\",\"password\":\"$PW\"}")"
check "fără sesiune => 401" 401 "$(req $A GET /api/files)"
check "login $U1" 200 "$(json $A POST /api/login "{\"username\":\"$U1\",\"password\":\"$PW\"}")"
check "login $U2" 200 "$(json $B POST /api/login "{\"username\":\"$U2\",\"password\":\"$PW\"}")"

echo "-- fișiere, criptare, validare tip"
printf 'Salut din Nimbus %s\n' "$RANDOM" > "$TMP/nota.txt"
check "upload nota.txt" 201 "$(req $A POST /api/files -F "file=@$TMP/nota.txt")"; FID=$(id_of)
req $A GET "/api/files/$FID" > /dev/null; cmp -s "$TMP/body" "$TMP/nota.txt" && check "download = original (decriptat)" 1 1 || check "download = original" 1 0
printf 'MZ\x90\x00' > "$TMP/factura.pdf"
check "executabil deghizat refuzat" 415 "$(req $A POST /api/files -F "file=@$TMP/factura.pdf")"
printf 'nu sunt png' > "$TMP/poza.png"
check "extensie falsă refuzată" 415 "$(req $A POST /api/files -F "file=@$TMP/poza.png")"
check "căutare în conținut" 200 "$(req $A GET '/api/search?q=Nimbus')"; grep -q '"match":"content"' "$TMP/body" && check "găsit în conținut" 1 1 || check "găsit în conținut" 1 0

echo "-- foldere, versiuni, coș"
check "creare folder" 201 "$(json $A POST /api/folders '{"name":"Documente","parentId":null}')"; DID=$(id_of)
check "mutare în folder" 200 "$(json $A PUT /api/files/$FID/move "{\"folderId\":$DID}")"
echo "versiunea 2" > "$TMP/v2.txt"
check "versiune nouă" 201 "$(req $A POST /api/files/$FID/versions -F "file=@$TMP/v2.txt")"
check "listă versiuni" 200 "$(req $A GET /api/files/$FID/versions)"; grep -q '"version":2' "$TMP/body" && check "v2 prezentă" 1 1 || check "v2 prezentă" 1 0
check "comentariu" 201 "$(json $A POST /api/files/$FID/comments '{"text":"arată bine"}')"

echo "-- control de acces și partajare"
check "$U2 NU vede fișierul lui $U1" 404 "$(req $B GET /api/files/$FID)"
check "partajare READ cu $U2" 201 "$(json $A POST /api/shares "{\"fileId\":$FID,\"username\":\"$U2\",\"permission\":\"READ\"}")"
check "$U2 poate descărca" 200 "$(req $B GET /api/files/$FID)"
check "$U2 (READ) nu poate încărca versiuni" 403 "$(req $B POST /api/files/$FID/versions -F "file=@$TMP/v2.txt")"
check "$U2 (READ) nu poate șterge" 403 "$(req $B DELETE /api/files/$FID)"
check "$U2 a primit notificare" 200 "$(req $B GET /api/notifications)"; grep -q 'partajat cu tine' "$TMP/body" && check "notificare partajare" 1 1 || check "notificare partajare" 1 0

echo "-- link public cu parolă și expirare"
check "creare link" 201 "$(json $A POST /api/files/$FID/links '{"expiresInHours":1,"password":"secret123","permission":"READ"}')"
TOKEN=$(sed -n 's/.*"token":"\([^"]*\)".*/\1/p' "$TMP/body")
check "info link public" 200 "$(req $TMP/anon GET /api/public/links/$TOKEN)"
check "parolă greșită" 401 "$(json $TMP/anon POST /api/public/links/$TOKEN/download '{"password":"gresit"}')"
check "parolă corectă" 200 "$(json $TMP/anon POST /api/public/links/$TOKEN/download '{"password":"secret123"}')"
check "link inexistent" 404 "$(req $TMP/anon GET /api/public/links/nu-exista)"

echo "-- coș"
check "folder în coș" 200 "$(req $A DELETE /api/folders/$DID)"
check "fișierul din folder e ascuns" 404 "$(req $A GET /api/files/$FID)"
check "restaurare folder" 200 "$(req $A POST /api/folders/$DID/restore)"
check "fișierul e înapoi" 200 "$(req $A GET /api/files/$FID)"

echo "-- CSRF și brute-force"
check "Origin străin blocat" 403 "$(json $A POST /api/folders '{"name":"x"}' -H 'Origin: https://evil.example')"
for i in 1 2 3 4 5; do json $TMP/x POST /api/login "{\"username\":\"$U2\",\"password\":\"gresit$i\"}" > /dev/null; done
check "cont blocat după 5 încercări" 429 "$(json $TMP/x POST /api/login "{\"username\":\"$U2\",\"password\":\"$PW\"}")"

echo "-- sesiuni"
check "listă sesiuni" 200 "$(req $A GET /api/sessions)"
TOKEN_A=$(awk '$6=="session"{print $7}' "$A")
check "logout" 200 "$(req $A POST /api/logout)"
check "tokenul vechi e revocat pe server" 401 "$(curl -s -o /dev/null -w '%{http_code}' -H "Cookie: session=$TOKEN_A" "$BASE/api/me")"

echo "== $pass OK, $fail FAIL"
[ "$fail" -eq 0 ]
