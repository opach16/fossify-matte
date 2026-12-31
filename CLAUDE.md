# Fossify matte: siedem aplikacji Fossify w stylu launchera

Rozmowa po polsku. Repozytorium trzyma tylko nasze zmiany, kod Fossify pobiera się do `work/` (poza gitem). Opis wydań i skryptów: `README.md`.

## Mapa
- `common/kotlin/MatteGlass.kt`: cały wspólny wygląd (ramka, zakładki, szukanie, zaznaczenie, menu, wiersze). `@APP@` zamienia się na nazwę aplikacji.
- `common/files/`: kolory, czcionka i wspólne napisy (`matte_words.xml`).
- `apps/<aplikacja>/files/…/MatteStyle.kt`: wygląd jednej aplikacji; `matte.patch`: zmiany w kodzie Fossify, jak najmniej linii.

## Wygląd
Wzorem jest styl ramek launchera `~/projects/launcher-matte-black` (tylko do odczytu): `panelF`, `row`, `command`, `buttons` w `UiList.java`, `cap`, `titled` w `UiHead.java`. Wymiary brać stamtąd, nie na oko.
- Zakładki albo tytuł leżą na linii ramki po lewej, akcje po prawej (`GlassFrame.setTabs`, `addAction`, `takeToolbar`). Nad ramką nic nie ma.
- Akcje to napisy małymi literami, nie ikony. Główna akcja ekranu jest w wierszu szukania (`GlassHeader.addSearchAction`), reszta pod `more`.
- Zaznaczenie: szary wiersz z paskiem akcentu, na ramce liczba, czynności w miejscu szukania (`addSelection`).
- Ramka 8 dp od boków, rogi 9, linia 16 dp pod paskiem stanu, treść 14 dp pod linią, wiersz szukania i przyciski 44, wiersz w dwóch liniach 57, w jednej 42.
- Akcent z `getProperPrimaryColor()`, nie wpisywać na sztywno. Interfejs tylko po angielsku, także na polskim telefonie (`localeFilters`, `useEnglish()` w `MatteCommon.kt`); nie dodawać `values-pl`.
- Fossify przy każdym `onResume` maluje kolory od nowa: sprawdzać ekran także po powrocie z innego.

Ten układ mają wszystkie siedem aplikacji.

## Praca
- Zmianę w `common/` skopiować też do `work/<aplikacja>` przed `scripts/save.sh`, bo `save.sh` nadpisuje `common/` plikami z `work/`.
- Kolejność: `build.sh`, `smoke.sh` na emulatorze, `save.sh`, `REV` w `app.conf` o 1 w górę.
- Do prób szybciej: w `work/<aplikacja>` `./gradlew :app:assembleFossDebug`. Nie budować przy włączonym emulatorze, bo kończy się pamięć: `GRADLE_MEM=-Xmx3g`, jedna budowa naraz, potem `./gradlew --stop`.
- Emulator: kopia `~/.cache/matte-launcher-avd` w katalogu tymczasowym, `-gpu lavapipe -feature -Vulkan`. Nigdy nie instalować na telefonie.
- Nic nie wysyłać na GitHub bez pytania. Kluczy podpisu nie czytać i nie dodawać do gita.
