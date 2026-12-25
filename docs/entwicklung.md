# Entwicklung mit Java 25

Gradle bezieht die Bibliotheken und das plattformunabhängige ZIP
`guru.interlis:interlis-validator-bindist` aus dem
[SOGEO-Snapshot-Repository](https://jars.sogeo.services/snapshots/).
In [gradle.properties](../gradle.properties) wählt `interlisVersion` die Version des
[Compiler-SDK](https://github.com/edigonzales/interlis-compiler). `validatorVersion` wählt
die fünf SDK-Module und das CLI-ZIP aus [interlis-validator](https://github.com/edigonzales/interlis-validator).
Die Plugins verwenden dieselbe Validator-API wie der ausgelieferte Starter. Für einen eigenständigen Checkout genügt folgender Build.

```sh
./gradlew check benchmarkClasses distZip testsuiteZip
build/install/dmav/bin/dmav test GWRC02c
```

Mit `--refresh-dependencies` holt Gradle bei Bedarf den neuesten Snapshot
derselben Version. Ein Snapshot kann sich unter derselben Versionsnummer ändern.

Für die neuen Prüfprofile, Basket-Regeln und HTTPS-Kataloge müssen die passenden
Snapshots beider Nachbarprojekte vorliegen. Bis zur Publikation gemeinsam bauen.

## Lokale Entwicklung

Mit einem zusätzlichen Gradle-Build lässt sich der Validator direkt aus dem
Arbeitsbaum testen. Wer auch Compiler oder Transferadapter ändert, bindet
beide Checkouts ein. Ohne `--include-build` verwendet Gradle die Snapshots.

```sh
./gradlew --include-build ../interlis-validator installDist
./gradlew --include-build ../interlis-validator test --tests '*ParcelTest'
./gradlew --include-build ../interlis-compiler --include-build ../interlis-validator check benchmarkClasses
```

Gradle baut die benötigten Projekte und das CLI-ZIP ohne lokale Maven-Publikation.
Das enthaltene Werkzeug lässt sich mit `build/install/dmav/validator/bin/interlis-validator --version --json` identifizieren.
Das Feld `gitCommit` bezeichnet den Stand des Validators.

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
und Geometriedienste. Hinweise zu [Topologie](topologie.md),
[Messungen](../benchmarks/README.md) und [Fremdquellen](../NOTICE.md) ergänzen
die Abnahme. GWRC10 ist in der Geowerkstatt-Quelle auskommentiert.

## CI und Snapshots

[GitHub Actions](../.github/workflows/ci.yml) prüft DMAV mit Java 25 auf Linux x86-64.
Der Workflow aktualisiert die SOGEO-Snapshots vor dem Build. Bei gemeinsamen
Änderungen zuerst die Compiler-Snapshots aus `interlis-compiler`, dann das SDK und
die CLI aus `interlis-validator` veröffentlichen und danach den DMAV-Build starten.
Pull Requests laufen ohne SOGEO-Zugangsdaten. Reine Markdown-Änderungen
lösen keinen automatischen Lauf aus.

Nach erfolgreichen Tests auf `main` veröffentlichen Push und manueller Start
Versionen mit der Endung `-SNAPSHOT` unter
[`guru.interlis.dmav:dmav-validation`](https://jars.sogeo.services/snapshots/guru/interlis/dmav/dmav-validation/).
Die CI vergleicht das Plattform-ZIP (`Linux-amd64`), die Testsuite (`testsuite`)
und das POM anschliessend byteweise mit den lokalen Dateien.
