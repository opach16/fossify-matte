#!/usr/bin/env bash
# Podpisuje APK i sprawdza, czy to właściwy klucz (signing-cert.sha256).
# Użycie: scripts/sign.sh dist/X-unsigned.apk     wynik: dist/X.apk
# Klucz: zmienne SIGNING_STORE_FILE, SIGNING_STORE_PASSWORD, SIGNING_KEY_ALIAS, SIGNING_KEY_PASSWORD,
# a na tym komputerze ~/.android-keys/keystore.properties.
. "$(dirname "$0")/lib.sh"
IN=${1:-}; [[ $IN == *-unsigned.apk && -f $IN ]] || die "podaj plik *-unsigned.apk"
OUT=${IN%-unsigned.apk}.apk
BT=$(build_tools); [ -n "$BT" ] || die "brak build-tools w Android SDK"

P=$HOME/.android-keys/keystore.properties
if [ -z "${SIGNING_STORE_FILE:-}" ] && [ -f "$P" ]; then
    get() { sed -n "s/^$1=//p" "$P"; }
    SIGNING_STORE_FILE=$(get storeFile); SIGNING_STORE_PASSWORD=$(get storePassword)
    SIGNING_KEY_ALIAS=$(get keyAlias); SIGNING_KEY_PASSWORD=$(get keyPassword)
fi
for v in SIGNING_STORE_FILE SIGNING_STORE_PASSWORD SIGNING_KEY_ALIAS SIGNING_KEY_PASSWORD; do
    [ -n "${!v:-}" ] || die "brak $v"; export "${v?}"
done

"$BT/zipalign" -f -P 16 4 "$IN" "$OUT.tmp"
"$BT/apksigner" sign --ks "$SIGNING_STORE_FILE" --ks-key-alias "$SIGNING_KEY_ALIAS" \
    --ks-pass env:SIGNING_STORE_PASSWORD --key-pass env:SIGNING_KEY_PASSWORD --v4-signing-enabled false "$OUT.tmp"
GOT=$("$BT/apksigner" verify --print-certs "$OUT.tmp" | sed -n 's/.*certificate SHA-256 digest: //p' | head -1)
WANT=$(tr -d '[:space:]' < "$ROOT/signing-cert.sha256")
[ "$GOT" = "$WANT" ] || { rm -f "$OUT.tmp"; die "APK podpisane innym kluczem niż dotychczasowe wersje"; }
mv "$OUT.tmp" "$OUT"
echo "$OUT"
