# Wspólne ustawienia skryptów. Dołączać przez: . "$(dirname "$0")/lib.sh"
set -euo pipefail
ROOT=$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)
die() { echo "BŁĄD: $*" >&2; exit 1; }

# load_app <aplikacja>: wczytuje app.conf (NAME, REPO, REV, MANUAL)
load_app() {
    APP=${1:-}
    APPDIR=$ROOT/apps/$APP
    [ -n "$APP" ] && [ -f "$APPDIR/app.conf" ] || die "nie ma aplikacji '$APP'. Dostępne: $(ls "$ROOT/apps" | xargs)"
    . "$APPDIR/app.conf"
    WORK=$ROOT/work/$APP
    KT=app/src/main/kotlin/org/fossify/$APP/helpers     # tu trafiają common/kotlin/*.kt
}

# latest_tag: numer najnowszego wydania Fossify (tylko zwykłe wersje X.Y.Z)
latest_tag() {
    local tags
    tags=$(git ls-remote --tags --refs "$REPO") || die "nie można odczytać wersji z $REPO"
    tags=$(sed 's#.*refs/tags/##' <<<"$tags" | grep -E '^[0-9]+\.[0-9]+\.[0-9]+$' | sort -V | tail -1) || true
    [ -n "$tags" ] || die "brak wydań w $REPO"
    echo "$tags"
}

prop() { sed -n "s/^$1=//p" "$WORK/gradle.properties" | tr -d '\r'; }

build_tools() {
    local sdk=${ANDROID_HOME:-$HOME/Android/Sdk}
    ls -d "$sdk"/build-tools/*/ 2>/dev/null | grep -E '/[0-9.]+/$' | sort -V | tail -1 | sed 's#/$##'
}
