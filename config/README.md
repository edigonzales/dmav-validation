# DMAV-Konfiguration

Die Verteilung enthält [dmav.ini](dmav.ini) für die 95 Regeln des Profils
`strict` und [dmav-gwr.ini](dmav-gwr.ini) für `strict-gwr`. Die zweite Datei
erbt die erste und ergänzt die GWR-Views für Bodenbedeckung, Einzelobjekte und Gebäudeadressen. Die
[lokalen Kennungen](ilidata.xml) bezeichnen jeweils eine INI-Datei.
Die Standardkonfiguration enthält weder Testdaten noch eine Gemeinde.

Die Kataloge in `config` und [testsuite](../testsuite/ilidata.xml) sind
XTF-2.3-Transfers für `DatasetIdx16` vom 21. November 2018. Der Validator
wählt das mitgelieferte Modell anhand des Headers und verwendet denselben
Transferplan für beide Kataloge. Auch die Ausgabe vom 10. Oktober 2022 wird
unterstützt. Die Version im XTF-Header bezeichnet das Katalogmodell.
Das Feld `version` im einzelnen Eintrag bezeichnet den jeweiligen Datensatz.

## Wozu dienen die Abschnitte pro Modell?

Eckige Klammern kennzeichnen in der INI einen Abschnitt. Eine einzelne
Fachprüfung lässt sich als allgemeines Zusatzmodell konfigurieren.

```ini
["PARAMETER"]
additionalModels="DMAV_FixpunkteKategorie3_Validierung_V1_1"
```

Bei jeder Lieferung wird dieses Prüfmodell aktiviert. Dieselbe Angabe unter
`[interlis.validator.model.DMAV_FixpunkteAVKategorie3_V1_1]` aktiviert es
nur, wenn das betreffende Primärmodell ausgewählt ist. So kann ein gemeinsames
Profil auch einzelne Lieferungen prüfen. Die View im Prüfmodell bestimmt
die Objektmenge. Die Bedingung in der INI bestimmt die Modellauswahl vor
der Kompilation. Die Zuordnung von Referenzdaten hängt von den später
gelesenen Baskets ab.

## Eigene Konfiguration

Mit `--config` wählst du den einzigen Einstieg. Für die Vererbung des
mitgelieferten Profils aus einem beliebigen Verzeichnis genügt beispielsweise
diese Datei `regional.ini`.

```ini
[CONFIGURATION]
baseConfig=ilidata:dmav.validation.strict.v1_1

[interlis.validator]
language=de
refmapping=file:refdata.xtf
```

`refdata.xtf` liegt hier neben der INI. Die Dateipfade in der Mapping-XTF
gelten relativ zu ihrem eigenen Verzeichnis. Ein kantonales Zusatzmodell
kann unter dem Abschnitt seines Fachmodells durch `additionalModels`
ergänzt werden. Lokale Modellquellen gibst du mit `--repository DIR` an.

```sh
bin/dmav validate --config regional.ini --scope 2548 --explain-config
bin/dmav validate --config regional.ini --scope 2548 daten.xtf
```

Die CLI hat Vorrang vor der aktuellen INI, eingebundenen Regeldateien
und Basisdateien. Die Modell- und Referenzlisten werden ergänzt.
`NULL` leert eine geerbte Liste. Für eine vollständig eigene Auswahl kann
`baseConfig` entfallen. `--profile` steuert weiterhin die verfügbaren
Modellquellen und die zugelassenen Plugins. Bei GWR müssen die passende
Konfiguration, eine Gemeinde und eine lokale Datenbank vorhanden sein.

```sh
bin/dmav validate --profile strict-gwr --model Einzelobjekte --explain-config --json
```

Dieser Aufruf zeigt die beiden aktivierten Prüfmodelle ohne Datenbankzugriff.
`--language fr` verwendet französische Meldungen aus der INI oder den
Modellmetadaten. Die Diagnose behält ihre Regelkennung und den Schweregrad.

Die [Beispiele der Testsuite](../testsuite/examples/README.md) sind lokal
ausführbar. Der [CLI-Vertrag](https://github.com/edigonzales/interlis-validator/blob/main/docs/usage/validator.md#ini-konfiguration)
beschreibt alle unterstützten Optionen.

Für Hoheitsgrenzen lädt die Quelle `municipalities` das
[Gemeindeverzeichnis](../docs/gemeinden.md) aus einer lokalen Datei oder
dem Cache. HTTP benötigt die ausdrückliche Option `--online-refdata`.
