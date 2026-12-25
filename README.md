# DMAV-Validierung 1.1

Die Distribution prüft lokale FULL-Transfers mit dem [INTERLIS-Validator](https://github.com/edigonzales/interlis-validator),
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
```

Die Validierung prüft 119 Primärobjekte ohne Verletzung und endet mit Code 0.
Der Test prüft einen gültigen und einen fehlerhaften FULL-Fall.
Mit `bin/dmav test` laufen alle 107 Paare.

Für einen Checkout mit JDK 25 erstellt `./gradlew installDist` die Installation
unter `build/install/dmav`.

## Dokumentation

[CLI, Profile und Exitcodes](docs/cli.md) · [Übersicht](docs/README.md) · [Entwicklung und Auslieferung](docs/entwicklung.md) · [Validator-CLI](https://github.com/edigonzales/interlis-validator/blob/main/docs/usage/validator.md)
