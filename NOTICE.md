# Quellen und mitgelieferte Komponenten

Die MIT-Lizenz im Projekt gilt für den eigenen Code. Originalmodelle,
abgeleitete Testdaten und eingebundene Bibliotheken behalten ihre Herkunft
und ihre jeweiligen Bedingungen. Die [Modelldokumentation](models/README.md)
und die [FULL-Testsuite](testsuite/README.md) nennen Quellen, Revisionen und
lokale Bearbeitungen. Die Java-Implementierung des GWR-Plugins ist eigenständig.

Der [Auszug aus dem amtlichen Ortschaftenverzeichnis](docs/gebaeudeadressen.md)
stammt vom Bundesamt für Landestopografie swisstopo und enthält drei
PLZ-Gebiete mit den zugehörigen Ortschaften.

Das Plattformpaket enthält den INTERLIS-Validator mit seinen Hinweisen unter
`validator/licenses` und die Java-Laufzeit mit Hinweisen unter `runtime/legal`.
Weitere Bibliotheken des Plattformpakets sind
[sqlite-jdbc](https://github.com/xerial/sqlite-jdbc) (Apache 2.0),
[JUnit](https://github.com/junit-team/junit-framework) (EPL 2.0) und
[OpenTest4J](https://github.com/ota4j-team/opentest4j) (Apache 2.0).
Die Versionen stehen in den JAR-Namen unter `plugins/gwr/lib` und `tests`.
Lizenztexte für Apache 2.0 und EPL 2.0 liegen unter `validator/licenses`.
Das separate Testsuite-ZIP enthält keine Java-Bibliotheken.

Die [Konfigurationsbeispiele](testsuite/examples/README.md) dokumentieren die
Originaldateien von SOGIS und Geowerkstatt sowie die lokalen Anpassungen.

Das [Gemeindeverzeichnis](docs/gemeinden.md) ist der unveränderte
[CSV-Auszug des Bundesamts für Statistik zum 1. Januar 2026](https://www.agvchapp.bfs.admin.ch/api/communes/snapshot?date=01-01-2026).
