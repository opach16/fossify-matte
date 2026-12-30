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
[ -z "$ROLE" ] || a shell cmd role add-role-holder "$ROLE" "$PKG"
if [ "$APP" = filemanager ]; then   # dostęp do plików i folder do próby
    a shell appops set "$PKG" MANAGE_EXTERNAL_STORAGE allow
    a shell 'mkdir -p /sdcard/AProba && echo proba > /sdcard/AProba/plik.txt'
fi
case $APP in   # w Zegarze i Kalkulatorze MainActivity nie przyjmuje wywołań z zewnątrz
    clock) START=SplashActivity ;;
    math) START=SplashActivity.Green ;;
    *) START=MainActivity ;;
esac
a shell am start -W -n "$PKG/org.fossify.$APP.activities.$START" >/dev/null
sleep 6; shot start; alive start
a shell dumpsys activity activities | grep -E 'topResumedActivity|ResumedActivity' | grep -q "$PKG" || die "$NAME: okno się nie otworzyło"

ui() { a shell uiautomator dump /sdcard/u.xml >/dev/null; a shell cat /sdcard/u.xml > "$T/u.xml"; }
tap() {   # tap <id>: naciska widok z ostatnio odczytanego ekranu
    local x1 y1 x2 y2
    read -r x1 y1 x2 y2 <<<"$(grep -o "resource-id=\"[^\"]*:id/$1\"[^>]*bounds=\"[^\"]*\"" "$T/u.xml" | head -1 | sed 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]"/\1 \2 \3 \4/')"
    [ -n "$y2" ] || die "brak przycisku $1"
    a shell input tap $(((x1 + x2) / 2)) $(((y1 + y2) / 2)); sleep 1
}
tapt() { sed -i "s/text=\"$1\" resource-id=\"[^\"]*\"/resource-id=\"x:id\/znaleziony\"/" "$T/u.xml"; tap znaleziony; }   # to samo, ale po tekście

case $APP in
    messages)
        a emu sms send 600100200 Proba >/dev/null; sleep 6
        a shell content query --uri content://sms/inbox --projection body | grep -q Proba || die "SMS nie dotarł"
        shot sms; alive "przychodzący SMS" ;;
    phone)
        # klawisze na głównym ekranie wpisują numer do wyszukiwarki
        ui; tap matte_keypad; ui; for k in 6 0 5; do tap "dialpad_${k}_holder"; done
        ui; grep -q 'text="605"[^>]*:id/top_toolbar_search"' "$T/u.xml" || die "klawisze nie wpisują numeru"
        shot keys; alive "klawisze"
        a shell input keyevent KEYCODE_SLEEP; sleep 2      # przy wygaszonym ekranie dzwoni na pełny ekran
        a emu gsm call 600100200 >/dev/null; sleep 8
        a shell dumpsys activity activities | grep -E 'ResumedActivity' | grep -q "$PKG/.*CallActivity" || die "ekran połączenia się nie otworzył"
        shot call; alive "przychodzące połączenie"
        a shell dumpsys telecom | grep -q "$PKG" || die "system nie używa tej aplikacji do połączeń"
        a emu gsm cancel 600100200 >/dev/null; sleep 3; alive "koniec połączenia" ;;
    contacts)
        c=content://com.android.contacts
        a shell content insert --uri $c/raw_contacts --bind account_type:n: --bind account_name:n:
        id=$(a shell content query --uri $c/raw_contacts --projection _id | sed -n 's/.*_id=\([0-9]*\).*/\1/p' | sort -n | tail -1)
        [ -n "$id" ] || die "nie udało się dodać kontaktu"
        d="a shell content insert --uri $c/data --bind raw_contact_id:i:$id --bind mimetype:s:vnd.android.cursor.item"
        $d/name --bind data1:s:Proba
        $d/phone_v2 --bind data1:s:600100200 --bind data2:i:2
        $d/email_v2 --bind data1:s:proba@example.com --bind data2:i:1
        a shell am force-stop "$PKG"
        a shell am start -W -n "$PKG/org.fossify.contacts.activities.MainActivity" >/dev/null; sleep 5
        shot list; alive "lista"
        cid=$(a shell content query --uri $c/raw_contacts/$id --projection contact_id | sed -n 's/.*contact_id=\([0-9]*\).*/\1/p')
        a shell am start -W -a android.intent.action.VIEW -d "$c/contacts/$cid" "$PKG" >/dev/null; sleep 5
        shot card; alive "karta kontaktu"
        a shell dumpsys activity activities | grep -E 'ResumedActivity' | grep -q "$PKG/.*ViewContactActivity" || die "karta kontaktu się nie otworzyła" ;;
    calendar)
        # wydarzenie z zewnątrz otwiera wypełniony formularz, zapis ma je pokazać na liście
        t=$(( ($(date +%s) + 3600) * 1000 ))
        a shell am start -W -a android.intent.action.INSERT -t vnd.android.cursor.dir/event -p "$PKG" \
            --es title Proba --el beginTime "$t" --el endTime "$((t + 1800000))" >/dev/null; sleep 5
        shot event; alive "formularz wydarzenia"
        a shell uiautomator dump /sdcard/u.xml >/dev/null; a shell cat /sdcard/u.xml > "$T/u.xml"
        grep -q 'text="Proba"' "$T/u.xml" || die "formularz wydarzenia się nie otworzył"
        xy=$(grep -o 'resource-id="[^"]*:id/save"[^>]*bounds="[^"]*"' "$T/u.xml" | sed 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]"/\1 \2 \3 \4/')
        read -r x1 y1 x2 y2 <<<"$xy"; [ -n "$y2" ] || die "brak przycisku zapisu"
        a shell input tap $(((x1 + x2) / 2)) $(((y1 + y2) / 2)); sleep 4
        # przy pierwszym zapisie aplikacja ostrzega o przypomnieniach, OK zapisuje wydarzenie
        a shell uiautomator dump /sdcard/u.xml >/dev/null; a shell cat /sdcard/u.xml > "$T/u.xml"
        xy=$(grep -o 'text="OK"[^>]*bounds="[^"]*"' "$T/u.xml" | sed 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]"/\1 \2 \3 \4/')
        read -r x1 y1 x2 y2 <<<"$xy"; [ -z "$y2" ] || { a shell input tap $(((x1 + x2) / 2)) $(((y1 + y2) / 2)); sleep 3; }
        a shell am force-stop "$PKG"
        a shell am start -W -n "$PKG/org.fossify.calendar.activities.MainActivity" >/dev/null; sleep 5
        shot list; alive "lista wydarzeń"
        a shell uiautomator dump /sdcard/u.xml >/dev/null; a shell cat /sdcard/u.xml | grep -q 'text="Proba"' || die "zapisanego wydarzenia nie ma na liście" ;;
    clock)
        # alarm ustawiony z zewnątrz ma zadzwonić na pełnym ekranie, przy wygaszonym telefonie
        now=$(a shell date +%s | tr -d '\r'); at=$(((now / 60 + 1) * 60)); [ $((at - now)) -ge 20 ] || at=$((at + 60))
        read -r h m <<<"$(a shell date -d "@$at" '+%H\ %M' | tr -d '\r')"
        a shell am start -W -a android.intent.action.SET_ALARM -p "$PKG" --ei android.intent.extra.alarm.HOUR $((10#$h)) \
            --ei android.intent.extra.alarm.MINUTES $((10#$m)) --es android.intent.extra.alarm.MESSAGE Proba \
            --ez android.intent.extra.alarm.SKIP_UI true >/dev/null; sleep 3
        a shell am start -W -a android.intent.action.SHOW_ALARMS -p "$PKG" >/dev/null; sleep 3
        shot alarms; alive "lista alarmów"
        # tykający zegar blokuje uiautomator, więc o alarm pytamy system
        a shell dumpsys alarm > "$T/alarms"; grep -q "$PKG" "$T/alarms" || die "alarm nie został zaplanowany"
        a shell input keyevent KEYCODE_SLEEP
        now=$(a shell date +%s | tr -d '\r'); sleep $((at > now ? at - now + 6 : 6))
        a shell dumpsys activity activities | grep -E 'ResumedActivity' | grep -q "$PKG/.*AlarmActivity" || die "alarm nie zadzwonił"
        shot ring; alive "dzwoniący alarm" ;;
    math)
        ui; for b in btn_7 btn_multiply btn_8 btn_equals; do tap "$b"; done
        shot result; alive "działanie"
        ui; grep -q 'text="56"' "$T/u.xml" || die "7 × 8 nie dało 56"
        tapt converter; sleep 2; shot units; alive "lista przeliczników"
        ui; tap unit_background; sleep 2; ui; tap btn_5
        shot converter; alive "przelicznik"
        ui; grep -q 'resource-id="[^"]*:id/top_unit_text"' "$T/u.xml" && grep -q 'text="5"[^>]*:id/top_unit_text"' "$T/u.xml" || die "przelicznik nie przyjął liczby" ;;
    filemanager)
        ui; tapt 'AProba\/'; sleep 2; shot folder; alive "folder"
        ui; grep -q 'text="plik.txt"' "$T/u.xml" || die "w folderze nie widać pliku"
        a shell rm -r /sdcard/AProba
        a shell input keyevent KEYCODE_BACK; sleep 1; ui; tapt storage; sleep 3
        shot storage; alive "analiza pamięci"
        ui; grep -q ':id/free_space_value"' "$T/u.xml" || die "analiza pamięci się nie otworzyła"
        ui; tap resources; sleep 2; shot resources; alive "zasoby"
        ui; grep -q 'text="Other place…"' "$T/u.xml" || die "lista zasobów się nie otworzyła" ;;
esac
echo "$NAME: próba na emulatorze udana"
