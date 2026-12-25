# Eine Lieferung prüfen

```sh
bin/dmav profiles
bin/dmav validate --profile lfp3 --scope 449 daten.xtf
bin/dmav validate --profile lfp3 --explain-config
```

`profiles` zeigt den Kurznamen und den Titel für die Anzeige in einer Anwendung.
Die [lokale Liste](../config/profiles.tsv) verweist auf die eigentlichen INI-Dateien.
`--profiles DATEI` wählt eine andere Liste. Die [Einrichtung](../config/README.md)
erfolgt einmal pro Installation. Ein vollständiges [Beispiel](../README.md) liegt im Paket.

Pro Lauf sind genau ein Profil, eine BFS-Nummer mit einer bis vier Ziffern und
eine Transferdatei erforderlich. `--explain-config` zeigt die Auflösung ohne
Fachprüfung und benötigt weder Gemeinde noch Daten. `0449` und `449` sind
unterschiedliche Mapping-Schlüssel. Bei einer numerischen GWR-Prüfung ergeben
beide den Wert 449. Die Zuordnung der Objekte zur Gemeinde wird nicht überprüft.

## Mehrere Modelle in einer Datei

```sh
bin/dmav validate --profiles testsuite/examples/local/profiles.tsv \
  --profile ga-bb --scope 449 testsuite/examples/local/ga-bb.xtf --json
```

Jedes ausgewählte Modell muss mindestens einen passenden Primärbasket haben.
Er darf leer sein. Weitere Headernamen allein sind unschädlich. Ein zusätzlicher
Fachbasket ist bei den mitgelieferten Profilen verboten. Beim Profil `ga-bb`
prüft der Validator die Gebäudeadressen gegen die publizierte Bodenbedeckung.
Die gelieferte Bodenbedeckung wird unabhängig davon geprüft. Ein fehlender
Mapping-Treffer führt zu einem unvollständigen Lauf. Das Beispiel erwartet
sechs geprüfte Objekte, zwei Einträge in `modelResults` und Code 0.

## Ergebnis lesen

| Code | Bedeutung |
|---|---|
| 0 | Alle anwendbaren Prüfungen abgeschlossen, keine Fehler. Warnungen sind möglich. |
| 1 | Fehler in der Lieferung. Auch `unchecked` und `completed` prüfen. |
| 2 | Aufruf oder Konfiguration ungültig. |
| 3 | Betriebsfehler, etwa eine fehlende lokale Datei. |
| 4 | Validator abgebrochen. |
| 5 | Prüfung unvollständig, etwa bei fehlendem Kontext oder einer fehlenden Offline-Kopie. |

`--json` enthält `validationScope`, Befunde, Quellen und die Ergebnisse pro Modell.
`completed` zeigt, ob der Lauf zu Ende geführt wurde. `unchecked` nennt offene
Regeln. `UNDEFINED_BY_DATA` bezeichnet einen fachlich undefinierten Wert.
`--log DATEI` und `--xtflog DATEI` schreiben vollständige Protokolle.
`--max-diagnostics N` beschränkt die Beispiele in Konsole und JSON.

## Optionen und Umstieg

- `--profile lfp3` ersetzt die automatische Modellauswahl und `--model`.
  `strict` und `strict-gwr` sind technische Modellverzeichnisse. Die
  [Übersicht](../models/README.md) nennt die wählbaren Profile und GWR-Varianten.
- `--online-refdata` erlaubt Abrufe für Kataloge, Konfiguration und Referenzen
  einschliesslich GWR. Die Modelle kommen aus dem Paket. `--data-repository`
  ergänzt ein Verzeichnis oder ein HTTPS-Repository.
- `--gwr DATEI|URL|auto` überschreibt die eingerichtete [Quelle](gwr.md).
  Nur die GWR-Prüfmodelle benötigen sie.
- `--storage memory|mvstore|file-pool`, `--temp-dir`, `--language`, `--verbose`,
  `--strict-charset` und `--` werden an den Validator weitergereicht.
- Für technische Aufrufe mit eigener `--config`, `--refdata`, `--partial`,
  `--parameter` oder mehreren Dateien steht der [eingebettete Validator](https://github.com/edigonzales/interlis-validator/blob/main/docs/usage/validator.md) zur Verfügung.

## Grundbestand

Die technischen Integrationstests prüfen weiterhin auch einen gemeinsamen
Datenbestand aus mehreren Dateien ohne getrennte Modellprüfungen. Der folgende
Aufruf dient ausschliesslich diesem Vergleich.

```sh
data=testsuite/datasets
validator/bin/interlis-validator --offline --repository models/strict \
  --plugin plugins/dmav-topology.jar --data-repository config --config testsuite/municipalities.ini --storage memory --json \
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

## Tests

`bin/dmav test` führt alle 107 Paare aus der [FULL-Testsuite](../testsuite/README.md) aus.
Ein Regelname wie `CH031151` oder ein Thema wie `Einzelobjekte` grenzt die Auswahl ein.
`bin/dmav test --all` schliesst technische Integrations- und Speichertests ein.
