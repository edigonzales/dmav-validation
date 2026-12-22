# DMAV-Validierung 1.1

Die Distribution prüft lokale FULL-Transfers mit dem INTERLIS-Validator,
dem Topologie-Plugin und den mitgelieferten [Modellprofilen](models/README.md).
Das Profil `strict` kennt 69 Zusatzregeln. `strict-gwr` ergänzt zwei EGID-Prüfungen.
Modell-, Daten- und Plugin-Downloads sind im Prüflauf deaktiviert.

## Schnellstart mit dem Plattform-ZIP

Das ZIP entpacken und im Ordner `dmav` ausführen. Unter Windows heisst der
Starter `bin\dmav.bat`. Eine Java-Laufzeit ist im Plattform-ZIP enthalten.

```sh
bin/dmav validate --refdata testsuite/datasets/Toleranzstufen.xtf \
  testsuite/datasets/FixpunkteKategorie3.xtf
bin/dmav test CH031151
bin/dmav test Einzelobjekte
bin/dmav test GWRC02a
bin/dmav test
```

`dmav test` führt alle 71 FULL-Paare aus. `dmav test --all` schliesst
die technischen Integrations- und Speichertests ein.

`dmav validate meine-daten.xtf` aktiviert die Zusatzmodelle anhand der
Fachmodelle im XTF-2.4-Header. Mehrere Primärdateien bilden zusammen einen
Datensatz. `--model Einzelobjekte` beschränkt die Auswahl der Zusatzmodelle.
Mit `--refdata DATEI` lassen sich mehrere lokale Referenzen einzeln angeben.
Sie liefern Vergleichsobjekte. `--partial` kennzeichnet einen Teilbestand.
Die [FULL-Testsuite](testsuite/README.md) beschreibt alle Referenzen und die
Ausführung mit anderen Validatoren.

| Thema | Regeln in strict | Zusätzlich in strict-gwr |
|---|---:|---|
| [FixpunkteKategorie3](docs/fixpunkte.md) | 22 | |
| [Einzelobjekte](docs/einzelobjekte.md) | 38 | GWRC02c |
| [Toleranzstufen und Nomenklatur](docs/perimeter.md) | 2 | |
| [Bodenbedeckung](docs/perimeter.md) | 4 | GWRC02a |
| [HoheitsgrenzenAV](docs/perimeter.md) | 3 | |

### Grundbestand

```sh
data=testsuite/datasets
bin/dmav validate --storage memory --json \
  --refdata testsuite/references/dmav/Grundstuecke.xtf \
  "$data/FixpunkteKategorie3.xtf" "$data/Toleranzstufen.xtf" \
  "$data/Nomenklatur.xtf" "$data/Einzelobjekte.xtf" \
  "$data/Bodenbedeckung.xtf" "$data/HoheitsgrenzenAV.xtf"
```

Der Lauf prüft 6 848 Primärobjekte mit 12 582 Referenzobjekten.
Er findet keine Verletzung und endet mit **Code 5**. Für 3 861 Messpunkte
in CH043452 und 436 in CH054351 fehlen vollständige Fixpunktbestände.
Eine LFP3-Höhe ist undefiniert. `viewConstraints` unterscheidet diese Fälle,
`unchecked` nennt die offenen Prüfungen. `mvstore` und `file-pool` sind
Alternativen zu `memory`. Eine nachgewiesene Verletzung hat Vorrang (Code 1).
Ein vollständiger Lauf ohne Fehler ergibt Code 0, falsche Aufrufparameter Code 2.

### GWR lokal zuschalten

```sh
bin/dmav validate --profile strict-gwr --scope 449 \
  --gwr testsuite/references/gwr/buildings.sqlite \
  testsuite/cases/Einzelobjekte/GWRC02c/valid.xtf
```

Die [GWR-Gegenprobe](docs/gwr.md) verwendet eine kleine synthetische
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

Die [INI-Dateien](config/README.md) wählen die Zusatzmodelle.
Eine eigene `--config` ersetzt den Einstieg des Profils. Die Standardregeln
können über `baseConfig=ilidata:dmav.validation.strict.v1_1` eingebunden werden.
Die [lokalen Beispiele](testsuite/examples/README.md) zeigen themen- und
gemeindebezogene Zuordnungen. Ohne aktiven Treffer im gesamten Lauf meldet
der Validator Code 5 und `completed: false`.

## Entwicklung mit Java 25

Als Build-Eingabe dient eine entpackte Validator-Distribution mit
`bin/interlis-validator`, `lib`, dem öffentlichen SDK 0.23, ObjectPool
und dem Modul `interlis-validation-host`. Für den aktuellen Entwicklungsstand
die beiden Repositories nebeneinander auschecken und den Validator zuerst
bauen. Die Quelle des Validators wird im DMAV-Build nicht verändert.

```sh
(cd ../interlis-java && ./gradlew :interlis-validator-cli:installDist)
./gradlew test distZip testsuiteZip
build/install/dmav/bin/dmav test GWRC02c
```

Bei anderer Verzeichnisstruktur `-PvalidatorHome=/pfad/zum/interlis-validator`
angeben. `./gradlew installDist` erstellt die lokale Installation mit dem
vorhandenen Java 25. `distZip` legt das plattformspezifische Paket samt
jlink-Laufzeit unter `build/distributions` ab. `testsuiteZip` benötigt keinen
Validator und erzeugt ein datenorientiertes ZIP mit Modellen, FULL-Dateien,
Referenzen und Dokumentation. Der erste Build benötigt Gradle und die
Maven-Abhängigkeiten im Cache oder einen Zugang zu deren Repositories.

Die beiden JPMS-Module `dmav-topology` und `ilivalid-gwr` registrieren
`ValidationFunctionProvider` über ServiceLoader. Sie sind getrennt baubar.
Der gemeinsame Validator stellt ObjectPool, Parameterbindung, Objektzugriff
und Geometriedienste. Hinweise zu [Topologie](docs/topologie.md),
[Messungen](benchmarks/README.md) und [Fremdquellen](NOTICE.md) ergänzen
die Abnahme. Weitere Zusatzmodelle wie Grundstücke und die übrigen
GWR-Funktionen sind vorerst nur als Modellquellen enthalten.

## CI und Snapshots

[GitHub Actions](.github/workflows/ci.yml) baut den im Workflow festgelegten
Commit von `interlis-java` und prüft DMAV mit Java 25 auf Linux x86-64.
Bei Änderungen an der Validator-API den Commit unter `ref` mitführen.
Pull Requests laufen ohne SOGEO-Zugangsdaten. Reine Markdown-Änderungen
lösen keinen automatischen Lauf aus.

Nach erfolgreichen Tests auf `main` veröffentlichen Push und manueller Start
Versionen mit der Endung `-SNAPSHOT` unter
[`guru.interlis.dmav:dmav-validation`](https://jars.sogeo.services/snapshots/guru/interlis/dmav/dmav-validation/).
Die CI vergleicht das Plattform-ZIP (`Linux-amd64`), die Testsuite (`testsuite`)
und das POM anschliessend byteweise mit den lokalen Dateien.
