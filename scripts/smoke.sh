#!/usr/bin/env bash
# Próba na uruchomionym emulatorze: instalacja, start, przychodzący SMS albo telefon, brak awarii.
# Użycie: scripts/smoke.sh <aplikacja> <plik.apk>     zrzuty: dist/smoke-<aplikacja>-*.png
# Niepodpisane APK dostaje tymczasowy klucz. TYLKO emulator, nigdy prawdziwy telefon.
. "$(dirname "$0")/lib.sh"
load_app "${1:-}"; APK=${2:-}; [ -f "$APK" ] || die "nie ma pliku $APK"
BT=$(build_tools); T=$(mktemp -d); trap 'rm -rf "$T"' EXIT
ADB=$(command -v adb || echo "${ANDROID_HOME:-$HOME/Android/Sdk}/platform-tools/adb")
SER=${ANDROID_SERIAL:-$("$ADB" devices | sed -n 's/^\(emulator-[0-9]*\)\tdevice$/\1/p')}
[[ $SER =~ ^emulator-[0-9]+$ ]] || die "potrzebny dokładnie jeden emulator albo ANDROID_SERIAL=emulator-…"
a() { timeout 90 "$ADB" -s "$SER" "$@"; }

if [[ $APK == *-unsigned.apk ]]; then
    keytool -genkeypair -keystore "$T/k.jks" -storepass proba123 -keypass proba123 -alias k \
        -keyalg RSA -keysize 2048 -validity 2 -dname CN=proba 2>/dev/null
    "$BT/zipalign" -P 16 4 "$APK" "$T/a.apk"
    "$BT/apksigner" sign --ks "$T/k.jks" --ks-pass pass:proba123 "$T/a.apk"
    APK=$T/a.apk
fi
PKG=org.fossify.$APP.matte
shot() { a exec-out screencap -p > "$ROOT/dist/smoke-$APP-$1.png"; }
alive() {
    a logcat -d -b crash > "$T/crash"
    if grep -q "$PKG" "$T/crash"; then cat "$T/crash" >&2; die "$NAME: awaria ($1)"; fi
    a shell pidof "$PKG" >/dev/null || die "$NAME nie działa ($1)"
}
mkdir -p "$ROOT/dist"
a logcat -b crash -c
a uninstall "$PKG" >/dev/null 2>&1 || true   # poprzednia próba miała inny klucz
a install -g "$APK" >/dev/null
a shell cmd role add-role-holder "$ROLE" "$PKG"
a shell am start -W -n "$PKG/org.fossify.$APP.activities.MainActivity" >/dev/null
sleep 6; shot start; alive start
a shell dumpsys activity activities | grep -E 'topResumedActivity|ResumedActivity' | grep -q "$PKG" || die "$NAME: okno się nie otworzyło"

case $APP in
    messages)
        a emu sms send 600100200 Proba >/dev/null; sleep 6
        a shell content query --uri content://sms/inbox --projection body | grep -q Proba || die "SMS nie dotarł"
        shot sms; alive "przychodzący SMS" ;;
    phone)
        a shell input keyevent KEYCODE_SLEEP; sleep 2      # przy wygaszonym ekranie dzwoni na pełny ekran
        a emu gsm call 600100200 >/dev/null; sleep 8
        a shell dumpsys activity activities | grep -E 'ResumedActivity' | grep -q "$PKG/.*CallActivity" || die "ekran połączenia się nie otworzył"
        shot call; alive "przychodzące połączenie"
        a shell dumpsys telecom | grep -q "$PKG" || die "system nie używa tej aplikacji do połączeń"
        a emu gsm cancel 600100200 >/dev/null; sleep 3; alive "koniec połączenia" ;;
esac
echo "$NAME: próba na emulatorze udana"
