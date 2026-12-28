#!/usr/bin/env bash
# Pobiera czysty kod Fossify i nakłada nasze zmiany.
# Użycie: scripts/prepare.sh <aplikacja> [wersja]     wynik: work/<aplikacja>
. "$(dirname "$0")/lib.sh"
load_app "${1:-}"
REF=${2:-$(latest_tag)}
[ ! -e "$WORK" ] || die "$WORK już istnieje. Zapisz zmiany (scripts/save.sh $APP) i usuń ten katalog."

mkdir -p "$ROOT/work"
# Pełna historia bez zawartości plików: 3-way dociąga stare wersje, gdy ich potrzebuje.
git -c advice.detachedHead=false clone -q --filter=blob:none --branch "$REF" "$REPO" "$WORK"
cd "$WORK"
echo "$NAME: Fossify $REF"

# Własne pliki. Plik o tej samej nazwie w Fossify to sygnał do sprawdzenia, nie do nadpisania.
overlay() {
    [ -d "$1" ] || return 0
    (cd "$1" && find . -type f -printf '%P\n') | while IFS= read -r f; do
        [ ! -e "$f" ] || die "Fossify dodało własny plik $f"
        mkdir -p "$(dirname "$f")"; cp "$1/$f" "$f"
    done
}
overlay "$ROOT/common/files"
overlay "$APPDIR/files"
mkdir -p "$KT"
for f in "$ROOT"/common/kotlin/*.kt; do
    [ ! -e "$KT/$(basename "$f")" ] || die "Fossify dodało własny plik $KT/$(basename "$f")"
    sed "s/@APP@/$APP/g" "$f" > "$KT/$(basename "$f")"
done

if ! git apply --3way "$APPDIR/matte.patch"; then
    git diff --name-only --diff-filter=U | sed 's/^/  konflikt: /' >&2
    die "zmiany nie pasują do $REF. Popraw pliki w $WORK, potem: scripts/save.sh $APP"
fi
git reset -q
