#!/usr/bin/env bash
# Wypisuje (JSON) aplikacje, których najnowsza wersja nie ma jeszcze wydania w tym repozytorium.
# Wydanie rozpoznaje po tagu <aplikacja>-<wersja Fossify>-m<REV>.
. "$(dirname "$0")/lib.sh"
DONE=$(git -C "$ROOT" ls-remote --tags --refs origin 2>/dev/null | sed 's#.*refs/tags/##') || {
    [ -z "${CI:-}" ] || die "nie można odczytać tagów repozytorium"; DONE=; }
OUT=
for d in "$ROOT"/apps/*/; do
    load_app "$(basename "$d")"
    UP=$(latest_tag); TAG=$APP-$UP-m$REV
    if grep -qxF "$TAG" <<<"$DONE"; then echo "$TAG: już wydane" >&2; continue; fi
    echo "$TAG: do zbudowania" >&2
    OUT+=${OUT:+,}$(printf '{"app":"%s","upstream":"%s","tag":"%s","title":"%s %s-m%s","manual":%s}' "$APP" "$UP" "$TAG" "$NAME" "$UP" "$REV" "$MANUAL")
done
echo "[$OUT]"
