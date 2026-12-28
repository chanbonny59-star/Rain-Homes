# Rain-Homes

Plugin GUI domow dla Paper 1.21+ (Java 21).

## Funkcje
- `/home` lub `/homes` otwiera menu 45-slotowe w stylu pokazanej grafiki.
- Maksymalnie 5 domow na gracza (limit mozna zmienic w config.yml).
- Lewy klik wolnego lozka tworzy dom w aktualnym miejscu; lewy klik zapisanego domu rozpoczyna teleportacje.
- Teleportacja trwa 5 sekund. Ruch lub otrzymanie obrazen anuluje teleportacje.
- Prawy klik zapisanego domu otwiera menu edycji: zmiana nazwy, usuniecie, zmiana ikony.
- Nazwe i ikone ustawia sie przez czat; ikona przyjmuje dowolny material Minecrafta, np. DIAMOND_BLOCK.
- Domy sa zapisywane w plugins/RainHomes/homes.yml.

## Budowanie
Wymagane: Java 21 i Maven 3.9+.

```bash
mvn clean package
```

Gotowy plik: `target/rain-homes-1.0.0.jar`.

## Instalacja
Skopiuj JAR do folderu `plugins/` serwera Paper 1.21+ i uruchom ponownie serwer.

## Komendy i uprawnienia
- `/home`, `/homes` — otwiera menu.
- `rainhomes.use` — domyslnie dla wszystkich graczy.

Konfiguracja znajduje sie w `plugins/RainHomes/config.yml`.
