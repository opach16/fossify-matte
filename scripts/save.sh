#!/usr/bin/env bash
# Zapisuje zmiany z work/<aplikacja> (albo z podanego katalogu) z powrotem do łatek.
# Użycie: scripts/save.sh <aplikacja> [katalog]
. "$(dirname "$0")/lib.sh"
load_app "${1:-}"; SRC=$(cd "${2:-$WORK}" && pwd)
cd "$SRC"
[ -z "$(git diff --name-only --diff-filter=U)" ] || git diff --check >/dev/null || die "zostały znaczniki konfliktów"
N=$(mktemp -d "$APPDIR/.save.XXXX"); trap 'rm -rf "$N"' EXIT
mkdir "$N/files"
git diff --binary --full-index HEAD > "$N/matte.patch"
git ls-files -z --others --exclude-standard | while IFS= read -r -d '' f; do
    k=$(basename "$f")
    if [ "$f" = "$KT/$k" ] && [ -f "$ROOT/common/kotlin/$k" ]; then
        sed "s/org\.fossify\.$APP\b/org.fossify.@APP@/g" "$f" > "$N/$k"; mv "$N/$k" "$ROOT/common/kotlin/$k"
    elif [ -f "$ROOT/common/files/$f" ]; then
        cp "$f" "$ROOT/common/files/$f"          # wspólne dla wszystkich aplikacji
    else
        mkdir -p "$N/files/$(dirname "$f")"; cp "$f" "$N/files/$f"
    fi
done
rm -rf "$APPDIR/files"; mv "$N/files" "$APPDIR/files"; mv "$N/matte.patch" "$APPDIR/matte.patch"
echo "Zapisano apps/$APP. Zmieniasz wygląd już wydanej wersji? Zwiększ REV w app.conf."
git -C "$ROOT" status --short
