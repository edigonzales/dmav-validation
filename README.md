# DMAV-Validierung 1.1

Für eine FULL-Prüfung wählst du ein Prüfprofil, eine Gemeinde und eine XTF-Datei.
Ein Profil kann mehrere Fachmodelle umfassen. Die [Modellübersicht](models/README.md)
zeigt, welche Prüfungen und Referenzen dazugehören.

## Lokal ausprobieren

Das Plattform-ZIP entpacken und im Verzeichnis `dmav` ausführen. Die Java-Laufzeit
ist enthalten. Unter Windows heisst der Starter `bin\dmav.bat`.

```sh
bin/dmav profiles
bin/dmav validate --profile lfp3 --scope 449 \
  --profiles testsuite/examples/local/profiles.tsv testsuite/datasets/FixpunkteKategorie3.xtf
```

Das Beispiel verwendet lokale Toleranzstufen und prüft 119 Objekte ohne Fehler.
Mit `bin/dmav test CH031151` prüfst du einen gültigen und einen fehlerhaften Fall.
`bin/dmav test` führt alle [107 FULL-Paare](testsuite/README.md) aus. Die [Falltabelle](testsuite/cases.tsv) nennt Referenzen und erwartete Ergebnisse.

## Eigene Lieferung

Nach der [einmaligen Einrichtung](config/README.md) durch die Fachstelle genügt

```sh
bin/dmav validate --profile lfp3 --scope 449 daten.xtf
```

`449` dient der Auswahl der Referenzen und der Parametrisierung. Die Prüfung
bestätigt keine Gemeindezugehörigkeit. Der Starter arbeitet standardmässig offline.
Für einen HTTPS-Abruf ist `--online-refdata` erforderlich.

## Dokumentation

[CLI, Profile und Exitcodes](docs/cli.md) · [Übersicht](docs/README.md) · [Entwicklung und Auslieferung](docs/entwicklung.md) · [Validator-CLI](https://github.com/edigonzales/interlis-validator/blob/main/docs/usage/validator.md)
