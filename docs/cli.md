# DMAV auf der Kommandozeile

## Schnellstart mit dem Plattform-ZIP

Das ZIP entpacken und im Ordner `dmav` ausführen. Unter Windows heisst der
Starter `bin\dmav.bat`. Eine Java-Laufzeit ist im Plattform-ZIP enthalten.

```sh
bin/dmav validate --refdata testsuite/datasets/Toleranzstufen.xtf \
  testsuite/datasets/FixpunkteKategorie3.xtf
bin/dmav test CH031151
bin/dmav test CH112352
bin/dmav test Einzelobjekte
bin/dmav test Grundstuecke
bin/dmav test Rohrleitungen
bin/dmav test Gebaeudeadressen
bin/dmav test GWRC02a
bin/dmav test
```

`dmav test` führt alle 107 FULL-Paare aus. `dmav test --all` schliesst
die technischen Integrations- und Speichertests ein.

`dmav validate meine-daten.xtf` aktiviert die Zusatzmodelle anhand der
Fachmodelle im XTF-2.4-Header. Mehrere Primärdateien bilden zusammen einen
Datensatz. `--model Einzelobjekte` beschränkt die Auswahl der Zusatzmodelle.
Mit `--refdata DATEI` lassen sich mehrere lokale Referenzen einzeln angeben.
Sie liefern Vergleichsobjekte. `--partial` kennzeichnet einen Teilbestand.
Die [FULL-Testsuite](../testsuite/README.md) beschreibt alle Referenzen und die
Ausführung mit anderen Validatoren.

| Thema | Regeln in strict | Zusätzlich in strict-gwr |
|---|---:|---|
| [FixpunkteKategorie3](fixpunkte.md) | 22 | |
| [Einzelobjekte](einzelobjekte.md) | 38 | GWRC02c |
| [Toleranzstufen und Nomenklatur](perimeter.md) | 2 | |
| [Bodenbedeckung](perimeter.md) | 4 | GWRC02a |
| [HoheitsgrenzenAV](perimeter.md) mit [Gemeindeverzeichnis](gemeinden.md) | 4 | |
| [Grundstücke](grundstuecke.md) | 11 | |
| [Gebäudeadressen](gebaeudeadressen.md) | 12 | GWRB01, GWRB02, GWRC02–05, GWRC07–09, GWRC13 |
| [Rohrleitungen](rohrleitungen.md) | 2 | |

### Grundbestand

```sh
data=testsuite/datasets
bin/dmav validate --config testsuite/municipalities.ini --storage memory --json \
  --scope 449 --refmapping testsuite/mappings/Gebaeudeadressen-449.xtf \
  "$data/Gebaeudeadressen.xtf" testsuite/references/dmav/Grundstuecke.xtf \
  "$data/FixpunkteKategorie3.xtf" "$data/Toleranzstufen.xtf" \
  "$data/Nomenklatur.xtf" "$data/Einzelobjekte.xtf" \
  "$data/Bodenbedeckung.xtf" "$data/HoheitsgrenzenAV.xtf" "$data/Rohrleitungen.xtf"
```

Der Lauf prüft 20 465 Primärobjekte. Die 12 582 Objekte aus dem Grundstücke-Basket
dienen zugleich den anderen Themen als Vergleichsdaten. Das Mapping
lädt die sechs Objekte des lokalen Ortschaftenauszugs als Referenzen.
Die INI bindet den BFS-Auszug vom 1. Januar 2026 mit 2 280 Zeilen ein.
Die bereits primär gelieferte Bodenbedeckung wird nur einmal gelesen.
Der Grundbestand enthält kein Bergwerk. Zwei der 95 Regeln haben deshalb
nur in den synthetischen FULL-Fällen Kandidaten.

Der Lauf findet keine Verletzung und endet mit **Code 5**. Vollständige
Fixpunktbestände fehlen für 3 861 Messpunkte in CH043452, 436 in CH054351
und zwölf Rechte in CH087351. Eine LFP3-Höhe, zwei Höhen bei Rohrleitungen und 1 466 Gesamtflächenmasse
sind fachlich undefiniert. `viewConstraints` unterscheidet diese Fälle,
`unchecked` nennt die offenen Prüfungen. `mvstore` und `file-pool` sind
Alternativen zu `memory`. Eine nachgewiesene Verletzung hat Vorrang (Code 1).
Ein vollständiger Lauf ohne Fehler ergibt Code 0, falsche Aufrufparameter Code 2.

### GWR lokal zuschalten

```sh
bin/dmav validate --profile strict-gwr --scope 449 \
  --gwr testsuite/references/gwr/buildings.sqlite \
  testsuite/cases/Einzelobjekte/GWRC02c/valid.xtf
```

Die [GWR-Gegenprobe](gwr.md) verwendet eine kleine synthetische
SQLite-Datei. Für eigene Prüfungen eine zur Gemeinde passende Datenbank
mitbringen. Der Standardlauf benötigt keine Datenbank.

## Konfiguration und Referenzdaten

```sh
bin/dmav validate --explain-config --model FixpunkteKategorie3
bin/dmav validate --refmapping testsuite/mappings/FixpunkteKategorie3.xtf \
  testsuite/datasets/FixpunkteKategorie3.xtf
bin/dmav validate --config testsuite/examples/sogis/fixpunkte.ini \
  --data-repository testsuite --scope 449 testsuite/datasets/FixpunkteKategorie3.xtf
```

Die [INI-Dateien](../config/README.md) wählen die Zusatzmodelle.
Eine eigene `--config` ersetzt den Einstieg des Profils. Die Standardregeln
können über `baseConfig=ilidata:dmav.validation.strict.v1_1` eingebunden werden.
Die [lokalen Beispiele](../testsuite/examples/README.md) zeigen themen- und
gemeindebezogene Zuordnungen. Ohne aktiven Treffer im gesamten Lauf meldet
der Validator Code 5 und `completed: false`.

## Optionen von `dmav validate`

| Option | Bedeutung |
|---|---|
| `--profile strict` oder `--profile strict-gwr` | Standardprofil mit 95 Regeln oder zusätzlich zwölf GWR-Prüfungen. |
| `--scope BFS` | Gemeindenummer mit einer bis vier Ziffern für die Auswahl der Referenzdaten und die GWR-Prüfung. |
| `--gwr DATEI`, `--gwr URL` oder `--gwr auto` | Lokale SQLite-Datenbank oder expliziter Abruf mit [Cache](gwr.md). |
| `--model THEMA` | Wählt ein Thema der Zusatzprüfung aus. Ohne Angabe gilt die Auswahl anhand der Eingaben. |
| `--config QUELLE` und `--explain-config` | Startkonfiguration ersetzen oder die aufgelöste Konfiguration anzeigen. |
| `--refmapping QUELLE` und `--data-repository ORDNER` | Mapping der Referenzquellen und lokales Verzeichnis für Datenkennungen. |
| `--refdata DATEI` und `--ref-model MODELL` | Referenzdatei einlesen oder ein zusätzlich erforderliches Modell bereitstellen. |
| `--repository ORDNER` | Zusätzliche lokale Modellquelle. |
| `--online-refdata` | Abruf konfigurierter Referenzquellen erlauben. Modellauflösung bleibt offline. |
| `--partial` und `--strict-charset` | Teilbestand kennzeichnen bzw. den Zeichenvorrat streng prüfen. |
| `--storage memory`, `mvstore` oder `file-pool` und `--temp-dir ORDNER` | Speicherstrategie und Arbeitsverzeichnis für temporäre Dateien. |
| `--language CODE` | Meldungssprache mit zwei oder drei Kleinbuchstaben. |
| `--json`, `--verbose` und `--max-diagnostics N` | Maschinenlesbarer Bericht, Laufhinweise auf stderr und Obergrenze für Diagnosebeispiele. |
| `--log DATEI` und `--xtflog DATEI` | Vollständiges Textprotokoll oder Fehlertransfer in XTF 2.3. |
| `--` | Alle nachfolgenden Argumente als Eingabepfade interpretieren. |

Die [Validator-Referenz](https://github.com/edigonzales/interlis-validator/blob/main/docs/usage/validator.md) erläutert Meldungen, Speicher und Exitcodes. Der DMAV-Starter unterstützt die oben aufgeführten Optionen.
