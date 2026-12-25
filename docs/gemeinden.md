# Gemeindeprüfung CH112352

`strict` und `strict-gwr` ergänzen die drei bisherigen Prüfungen der
Hoheitsgrenzen durch die [lokale View](../models/local/DMAV_HoheitsgrenzenAV_Gemeinde_Validierung_V1_0.ili).
Das [Geowerkstatt-Original](../models/upstream/geowerkstatt/DMAV_V1_0_HoheitsgrenzenAV_Validierung.ili)
verwendet Gemeinden95. Unsere Variante liest das nicht geometrische
[amtliche Verzeichnis des BFS](https://www.agvchapp.bfs.admin.ch/api/communes/snapshot?date=01-01-2026)
über die flache Klasse [AdministrativeUnit](../models/local/BFS_Municipalities_V1.ili).
Die offiziellen Validierungsmodelle bleiben unverändert.

## Ausführen

Im entpackten Paket funktionieren diese Aufrufe ohne Netzwerk und ohne GWR.

```sh
bin/dmav test CH112352
bin/dmav validate --json --profiles testsuite/examples/local/profiles.tsv --profile hg --scope 449 \
  testsuite/datasets/HoheitsgrenzenAV.xtf
```

Das [FULL-Paar](../testsuite/cases/HoheitsgrenzenAV/CH112352) verwendet
[Sauge mit BFS-Nummer 449](../testsuite/references/synthetic/Sauge.csv)
und ein Quadrat von 5 m Seitenlänge. Der Negativfall trägt den Namen SaugeX.
Für reproduzierbare Läufe mit `strict-gwr` gibt es
[municipalities-gwr.ini](../testsuite/municipalities-gwr.ini).

Die [Datei für die Integrationstests](../testsuite/references/bfs/municipalities.csv) hat den
Stichtag 1. Januar 2026 und den SHA-256-Wert
`a8c848bfcf8c1d54f2893dc57a41e7f104ab565a4d386fa9955f9fabdb35c8d0`.
Sie enthält 26 Kantone, 144 Bezirke und 2 110 Gemeinden. Die 2 280 Datensätze
haben nur 2 269 verschiedene HistoricalCode-Werte. Der Reader vergibt
deshalb synthetische Zeilenidentitäten. Die Datei dient ausschliesslich als
Referenz. Der Validator prüft für diese Objekte keine Fachregeln.

Für eine eigene lokale CSV eine INI neben der Datei anlegen und mit
dem allgemeinen Validator über `--config` übergeben. Im Starter kann das Profil `hg` die Quelle wie im [lokalen Beispiel](../testsuite/examples/local/hg.ini) ändern.

```ini
[CONFIGURATION]
baseConfig=ilidata:dmav.validation.strict.v1_1

[interlis.validator.datasource.municipalities]
source=file:gemeinden.csv
```

Alternativ zeigt das [Geowerkstatt-Beispiel](../testsuite/examples/geowerkstatt/meta.ini)
die Auswahl über den lokalen Katalog. Für einen aktuellen Online-Stand gilt
die URL aus [dmav.ini](../config/dmav.ini).

```sh
bin/dmav validate --online-refdata --profile hg --scope 449 hoheitsgrenzen.xtf
```

Erst ein primärer Hoheitsgrenzen-Basket löst die Auswahl aus.
Der Host setzt beim Abruf das Tagesdatum in der Zeitzone Europe/Zurich ein.
Der gemeinsame HTTP-Cache unter `~/.interlis/reference-data` verwendet eine
TTL von zwölf Stunden, auch über Mitternacht. Ein lokaler Pfad wird direkt
geöffnet. Die Freigabe gilt auch für konfigurierte GWR-Prüfungen. Ohne frischen Cache
und ohne Online-Freigabe bleibt die Gemeindeprüfung offen. Die bisherigen
Prüfungen laufen weiter. Ein fehlender expliziter Dateipfad oder ein
fehlgeschlagener Abruf ist ein Betriebsfehler (Code 3).

## Auswertung

Der Filter beschränkt die Auswahl auf Level 3. BFSNummer wird numerisch,
Name als exakter Text verglichen. Der Wert im Gemeindeobjekt entscheidet,
auch wenn die CLI zusätzlich einen Scope erhalten hat. Ein vorbereiteter
Hashindex über beide Attribute bewahrt doppelte Vorkommen. Die Zahl der
Treffer wird einmal pro Gemeinde als View-Attribut berechnet.

| Treffer | Fiktiv = FALSE | Fiktiv = TRUE |
|---|---|---|
| 0 | Verletzung | Offen |
| 1 | Erfüllt | Erfüllt |
| Mehrere | Verletzung | Verletzung |

Nur im Fall eines fehlenden fiktiven Eintrags fragt die Regel einen
separaten Bestand `Supplement.AdditionalArea` ab. Dafür wird vorerst kein
Datensatz mitgeliefert. Der fehlende Kontext lässt CH112352 ungeprüft
(Code 5). Eine belegte Verletzung hat Vorrang (Code 1). Die Spalte
`Fiktiv` ist kein genereller Ausschluss. Für weitere Angaben siehe
[Messungen](../benchmarks/README.md#gemeinden).
