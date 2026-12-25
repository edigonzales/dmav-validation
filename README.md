# DMAV-Validierung 1.1

Die Distribution prüft lokale FULL-Transfers mit dem INTERLIS-Validator,
dem Topologie-Plugin und den mitgelieferten [Modellprofilen](models/README.md).
Das Profil `strict` kennt 95 Zusatzregeln. `strict-gwr` ergänzt zwei EGID-Prüfungen und zehn [GWR-Regeln für Gebäudeadressen](docs/gwr.md) auf insgesamt 107.
Die Validierung läuft standardmässig offline. Für [CH112352](docs/gemeinden.md) lässt sich der BFS-Abruf mit `--online-refdata` erlauben. Der Starter kann vorab mit [`--gwr auto`](docs/gwr.md#zwölf-stunden-cache) den GWR-Auszug laden.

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
Die [FULL-Testsuite](testsuite/README.md) beschreibt alle Referenzen und die
Ausführung mit anderen Validatoren.

| Thema | Regeln in strict | Zusätzlich in strict-gwr |
|---|---:|---|
| [FixpunkteKategorie3](docs/fixpunkte.md) | 22 | |
| [Einzelobjekte](docs/einzelobjekte.md) | 38 | GWRC02c |
| [Toleranzstufen und Nomenklatur](docs/perimeter.md) | 2 | |
| [Bodenbedeckung](docs/perimeter.md) | 4 | GWRC02a |
| [HoheitsgrenzenAV](docs/perimeter.md) mit [Gemeindeverzeichnis](docs/gemeinden.md) | 4 | |
| [Grundstücke](docs/grundstuecke.md) | 11 | |
| [Gebäudeadressen](docs/gebaeudeadressen.md) | 12 | GWRB01, GWRB02, GWRC02–05, GWRC07–09, GWRC13 |
| [Rohrleitungen](docs/rohrleitungen.md) | 2 | |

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

Gradle bezieht die Bibliotheken und das plattformunabhängige ZIP
`guru.interlis:interlis-validator-bindist` aus dem
[SOGEO-Snapshot-Repository](https://jars.sogeo.services/snapshots/).
`interlisVersion` in [gradle.properties](gradle.properties) bestimmt die
gemeinsame Version. Für einen eigenständigen Checkout genügt folgender Build.

```sh
./gradlew check benchmarkClasses distZip testsuiteZip
build/install/dmav/bin/dmav test GWRC02c
```

Mit `--refresh-dependencies` holt Gradle bei Bedarf den neuesten Snapshot
derselben Version. Ein Snapshot kann sich unter derselben Versionsnummer ändern.

### Gemeinsam mit interlis-java entwickeln

Für lokale Änderungen in beiden Repositories den Pfad zum Checkout von
`interlis-java` beim Gradle-Aufruf angeben.

```sh
./gradlew --include-build ../interlis-java installDist
./gradlew --include-build ../interlis-java test --tests '*ParcelTest'
./gradlew --include-build ../interlis-java test --tests '*PipelineTest'
./gradlew --include-build ../interlis-java test --tests '*AddressTest'
```

Gradle ersetzt die SDK-Module und das Validator-ZIP durch die Projekte des
eingebundenen Builds. Es baut die benötigten Artefakte selbst. Eine lokale
Maven-Veröffentlichung entfällt. Ohne `--include-build` gilt wieder die
Repository-Version.

Die Plugins verwenden `interlis-validation` als `compileOnlyApi`.
Der Starter lädt die Validator-CLI aus `validator/lib` in einem eigenen
JVM-Prozess. Tests und Benchmarks verwenden die öffentlichen SDK-Module.
`./gradlew installDist` erstellt die lokale Installation mit dem
vorhandenen Java 25. `distZip` legt das plattformspezifische Paket samt
jlink-Laufzeit unter `build/distributions` ab. `testsuiteZip` benötigt keinen
Validator und erzeugt ein datenorientiertes ZIP mit Modellen, FULL-Dateien,
Referenzen und Dokumentation. Der erste Build benötigt Gradle und die
Maven-Abhängigkeiten im Cache oder einen Zugang zu deren Repositories.

Die beiden JPMS-Module `dmav-topology` und `ilivalid-gwr` registrieren
`ValidationFunctionProvider` über ServiceLoader. Sie sind getrennt baubar.
Der gemeinsame Validator stellt die allgemeinen Funktionen, Parameterbindung, Objektzugriff
und Geometriedienste. Hinweise zu [Topologie](docs/topologie.md),
[Messungen](benchmarks/README.md) und [Fremdquellen](NOTICE.md) ergänzen
die Abnahme. GWRC10 ist in der Geowerkstatt-Quelle auskommentiert.

## CI und Snapshots

[GitHub Actions](.github/workflows/ci.yml) prüft DMAV mit Java 25 auf Linux x86-64.
Der Workflow aktualisiert die SOGEO-Snapshots vor dem Build. Bei gemeinsamen
Änderungen zuerst den Snapshot von `interlis-java` über dessen Main-CI
veröffentlichen und danach den DMAV-Build starten.
Pull Requests laufen ohne SOGEO-Zugangsdaten. Reine Markdown-Änderungen
lösen keinen automatischen Lauf aus.

Nach erfolgreichen Tests auf `main` veröffentlichen Push und manueller Start
Versionen mit der Endung `-SNAPSHOT` unter
[`guru.interlis.dmav:dmav-validation`](https://jars.sogeo.services/snapshots/guru/interlis/dmav/dmav-validation/).
Die CI vergleicht das Plattform-ZIP (`Linux-amd64`), die Testsuite (`testsuite`)
und das POM anschliessend byteweise mit den lokalen Dateien.
