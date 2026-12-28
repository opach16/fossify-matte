#!/usr/bin/env bash
# Buduje NIEPODPISANE APK z work/<aplikacja>. Nie potrzebuje klucza i nie powinien go widzieć.
# Użycie: scripts/build.sh <aplikacja>     wynik: dist/<aplikacja>-<wersja>-m<nr>-unsigned.apk
. "$(dirname "$0")/lib.sh"
load_app "${1:-}"
[ -d "$WORK" ] || die "najpierw: scripts/prepare.sh $APP"
[ ! -e "$WORK/keystore.properties" ] || die "usuń $WORK/keystore.properties, podpisuje dopiero sign.sh"
unset SIGNING_KEY_ALIAS SIGNING_KEY_PASSWORD SIGNING_STORE_FILE SIGNING_STORE_PASSWORD

[[ $REV =~ ^[1-9][0-9]?$ ]] || die "REV w app.conf musi być liczbą 1-99"
BASE_CODE=$(prop VERSION_CODE); [[ $BASE_CODE =~ ^[0-9]+$ ]] || die "nie znam VERSION_CODE"
VERSION=$(prop VERSION_NAME)-m$REV
CODE=$((BASE_CODE * 100 + REV))

if [ -z "${CI:-}" ]; then   # ten komputer: JDK i SDK z katalogu domowego
    J=$(ls -d "$HOME"/.jdks/jdk-21* 2>/dev/null | tail -1); [ -z "$J" ] || export JAVA_HOME=$J
    export ANDROID_HOME=${ANDROID_HOME:-$HOME/Android/Sdk}
fi
cd "$WORK"
./gradlew :app:assembleFossRelease --no-daemon --console=plain \
    -Dorg.gradle.jvmargs="${GRADLE_MEM:--Xmx4g}" \
    -PVERSION_NAME="$VERSION" -PVERSION_CODE="$CODE"

mapfile -t APKS < <(find app/build/outputs/apk/foss/release -name '*-unsigned.apk')
[ ${#APKS[@]} -eq 1 ] || die "spodziewane jedno niepodpisane APK, jest ${#APKS[@]}"
mkdir -p "$ROOT/dist"
cp "${APKS[0]}" "$ROOT/dist/$APP-$VERSION-unsigned.apk"
echo "dist/$APP-$VERSION-unsigned.apk (kod wersji $CODE)"
