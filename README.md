# Fossify matte

Nieoficjalne wersje aplikacji [Fossify](https://github.com/FossifyOrg) w stylu matte-black. Wszystkie wyglądają jak okna fzf i Neovima: płaskie czarne tło, treść w cienkiej zaokrąglonej ramce z pomarańczowym tytułem, a na dole szukanie ze znakiem `❯`. Układ jest taki jak w launcherze: zakładki i akcje to napisy na linii ramki. Interfejs jest tylko po angielsku, także na polskim telefonie. Projekt nie jest związany z zespołem Fossify.

| Aplikacja | Katalog | Identyfikator |
|---|---|---|
| Wiadomości | `apps/messages` | `org.fossify.messages.matte` |
| Telefon | `apps/phone` | `org.fossify.phone.matte` |
| Kontakty | `apps/contacts` | `org.fossify.contacts.matte` |
| Kalendarz | `apps/calendar` | `org.fossify.calendar.matte` |
| Zegar | `apps/clock` | `org.fossify.clock.matte` |
| Kalkulator | `apps/math` | `org.fossify.math.matte` |
| Menedżer plików | `apps/filemanager` | `org.fossify.filemanager.matte` |

Repozytorium trzyma tylko nasze zmiany. Kod Fossify pobiera się przy budowaniu.

## Co się dzieje samo

Codziennie GitHub Actions (`.github/workflows/aktualizacje.yml`):

1. sprawdza, czy Fossify wydało nową wersję (`check.sh`),
2. pobiera jej kod i nakłada łatki (`prepare.sh`),
3. buduje niepodpisane APK (`build.sh`),
4. uruchamia je na emulatorze, z próbnym SMS-em albo połączeniem (`smoke.sh`),
5. podpisuje i tworzy wydanie (`sign.sh`). Dopiero ten krok widzi klucz, a kod z Fossify już się w nim nie uruchamia.

Jeśli któryś krok się nie uda, wydania nie ma, a GitHub wysyła maila. Na telefonie zostaje poprzednia wersja.

**Telefon czeka na zatwierdzenie** (`MANUAL=true`): wydanie powstaje jako „pre-release”, którego Obtainium nie pobiera. Obejrzyj zrzuty z próby (Actions → uruchomienie → Artifacts), potem w wydaniu wybierz Edit, odznacz „Set as a pre-release” i zapisz.

## Pierwsze uruchomienie

1. Zrób kopię `~/.android-keys` poza tym komputerem. Bez tego klucza nie da się wydać aktualizacji.
2. Na GitHubie utwórz puste, publiczne repozytorium.
3. W Settings → Secrets and variables → Actions dodaj:

   | Sekret | Skąd |
   |---|---|
   | `SIGNING_KEYSTORE_BASE64` | wynik `base64 -w0 ~/.android-keys/fossify-matte.jks` |
   | `SIGNING_STORE_PASSWORD` | `storePassword` z `~/.android-keys/keystore.properties` |
   | `SIGNING_KEY_ALIAS` | `keyAlias` z tego samego pliku |
   | `SIGNING_KEY_PASSWORD` | `keyPassword` z tego samego pliku |

4. Dopiero potem wyślij kod na gałąź `main`. Pierwsze budowanie ruszy samo.

## Zasoby innych aplikacji w Menedżerze plików

Zakładka `resources` otwiera pliki Nextclouda, Termuksa i innych aplikacji, które udostępniają je systemowi (Storage Access Framework). Android wymaga, żeby każdy folder raz wskazać w oknie systemowym; potem zostaje na liście. Kod: `ResourcesActivity`, `ResourcesAdapter`, `DocumentTrees`.

## Obtainium na telefonie

Dodaj to samo repozytorium osobno dla każdej aplikacji. Zmienia się tylko pierwszy wiersz:

| Ustawienie | Wartość |
|---|---|
| Filtruj tytuły wydań (RegEx) | `^Wiadomości`, `^Telefon`, `^Kontakty`, `^Kalendarz`, `^Zegar`, `^Kalkulator` albo `^Menedżer plików` |
| RegEx do wyodrębniania wersji | `[0-9.]+-m[0-9]+` |
| Używaj starszych wydań w razie błędu | włączone |
| Uwzględniaj wersje wstępne | wyłączone |

## Zmiana wyglądu

```bash
scripts/prepare.sh messages     # kod z łatkami w work/messages
# ...zmiany w work/messages...
scripts/build.sh messages       # dist/messages-…-unsigned.apk
scripts/sign.sh dist/messages-…-unsigned.apk
scripts/save.sh messages        # zapis do apps/messages
```

Potem zwiększ `REV` w `app.conf`, inaczej automat uzna tę wersję za już wydaną. Styl trzymać w `files/`, a w `matte.patch` jak najmniej linii: to one mogą wejść w konflikt z nowym kodem.

Gdy łatki przestaną pasować, `prepare.sh` wskaże pliki z konfliktem w `work/`. Trzeba je poprawić, zbudować i zapisać przez `save.sh`.

Pliki w `common/` są wspólne dla wszystkich aplikacji: `MatteGlass.kt` to wygląd (ramka, szukanie, klawisze, zakładki, wiersze), `MatteCommon.kt` i `FrameDrawable.kt` to starsze ramki, a `files/` to kolory i czcionka. Po ich zmianie zbuduj wszystkie aplikacje i zwiększ `REV` w każdej, w której wygląd się zmienił.

## Wersje

`1.11.1-m1` to Fossify 1.11.1 z naszą poprawką nr 1. Kod wersji: kod Fossify × 100 + `REV`.

## Nowa aplikacja

Dodaj `apps/<nazwa>/app.conf`, gdzie nazwa to końcówka pakietu `org.fossify.<nazwa>`, oraz zapisz zmiany przez `scripts/save.sh <nazwa> <katalog>`. Próbę dla niej można dopisać w `smoke.sh`.

## Licencje

Kod: GPL-3.0 (`LICENSE`), tak jak Fossify. Czcionka Caskaydia Mono: SIL OFL 1.1 (`common/FONT-LICENSE`).
