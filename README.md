# Rain-Homes 1.1.0

Fancy GUI system domow dla Paper 1.21.6+ i Java 21.

## Funkcje
- `/home` lub `/homes` otwiera dopracowane menu 45-slotowe.
- Pięć niezależnych slotów. Kliknięcie łóżka nr 5 tworzy dom w slocie nr 5 — sloty nie przesuwają się i nie są zapełniane po kolei.
- Lewy klik pustego slotu zapisuje aktualną pozycję; lewy klik zajętego slotu rozpoczyna teleportację.
- Teleportacja trwa 5 sekund i anuluje się po ruchu lub otrzymaniu obrażeń.
- Prawy klik domu otwiera panel edycji.
- Zmiana nazwy otwiera natywny edytor tabliczki Minecrafta (sign editor).
- Zmiana ikony otwiera katalog wszystkich materiałów-itemów Minecrafta, z paginacją.
- Zmiana ikony, nazwy i lokalizacja domu są zapisywane po restarcie.
- Dane: `plugins/RainHomes/homes.yml`.

## Wymagania
- Paper 1.21.6 lub nowszy
- Java 21
- Maven 3.9+

Edytor wirtualnej tabliczki używa Paper API `openVirtualSign` i `UncheckedSignChangeEvent`, dlatego wymagany jest Paper 1.21.6+.

## Budowanie
```bash
mvn clean package
```
JAR: `target/rain-homes-1.1.0.jar`.

## Instalacja
Skopiuj JAR do folderu `plugins/` serwera Paper i uruchom ponownie serwer.

## Komendy
- `/home` — otwiera menu.
- `/homes` — alias menu.
- Uprawnienie: `rainhomes.use` (domyślnie każdy gracz).

Ustawienia zmienisz w `plugins/RainHomes/config.yml`.
