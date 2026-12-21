# Validierung messen

Nach dem [Build des Validators](../README.md) im DMAV-Projekt starten.

```sh
./gradlew benchmark
./gradlew benchmark -Pdataset=--perimeter
./gradlew benchmark -Pdataset=--land-cover
```

Der [SDK-Vergleich](DmavBenchmark.java) verwendet Java 25 mit 512 MiB Heap und
den In-Memory-Speicher. Modellkompilation, Planung und das Laden der XTF-Bytes
liegen ausserhalb der Zeitmessung. Die Messung beginnt mit dem Anlegen der
Sitzung und umfasst Dekodierung und Validierung. Die Reihenfolge der Pläne
wechselt pro Runde. Nach 5, 3 bzw. 2 Aufwärmrunden werden 9, 7 bzw. 3
Durchgänge pro Plan gemessen. Laufzeit und Allokationen sind Mediane.
Die allokierten Bytes des aufrufenden Threads sind kein Spitzenwert für
den belegten Heap. Gespeicherte Bytes, Scans und Nutzlastzugriffe stammen
aus dem ersten Messdurchgang. Jeder Durchgang prüft auch das fachliche Ergebnis.

## Referenzdaten für die Fixpunkte

```sh
./gradlew benchmark -Pdataset=--references
```

Diese Messung liest die Dateien innerhalb der gemessenen Zeitspanne.
Sie verwendet dieselben 119 Primärobjekte, die 22 Zusatzregeln und dieselbe
Toleranzstufen-Datei. Fachschema, Mapping-Schema und Prüfplan sind vorbereitet.
Pro Durchgang wird eine neue Sitzung angelegt. Die zweite Variante liest
und validiert zusätzlich das Mapping, die dritte liest auch den lokalen
Katalog. Der XTF-2.3-Transferplan für `DatasetIdx16` ist beim Laden der
Profilkonfiguration bereits entstanden. Der Index und sein Reader entstehen
in jedem Katalogdurchgang neu. Nach vier Aufwärmrunden folgen neun Messungen pro Variante in
wechselnder Reihenfolge.

| Auswahl | Median | Allokationen des Threads | Gelesene Eingabedateien | Scans | Nutzlastzugriffe |
|---|---:|---:|---:|---:|---:|
| Direkt | 24,06 ms | 32 117 904 B | 2 | 16 | 494 |
| Mapping | 24,63 ms | 32 113 808 B | 3 | 16 | 494 |
| Mapping und ilidata | 25,82 ms | 32 305 088 B | 4 | 16 | 494 |

Lokaler Lauf vom 21. Dezember 2026 mit Java 25, 512 MiB Heap und
In-Memory-Speicher. In allen Varianten belegen die gespeicherten Werte
351 063 Bytes. Die Dateianzahl ergibt sich aus den geöffneten Eingaben
des Versuchs. Der Katalog kostete in dieser Messung gegenüber dem reinen
Mapping 1,19 ms zusätzlich. Die einmalige Kompilation des Katalogmodells
ist darin nicht enthalten.

## Migration am 21. Dezember 2026

Für den gemeinsamen Grundbestand liefen vor und nach der Trennung alle drei
Speichervarianten mit demselben Dateninhalt. Der Vergleich der JSON-Berichte
berücksichtigt die neuen Eingabepfade und die Reihenfolge der Zähler.
Alle 69 Zusatzregeln, Zählungen, Meldungen und offenen Prüfungen blieben gleich.

| Speicher | Zeit vorher | Zeit mit Starter | Max. RSS vorher | Max. RSS mit Starter |
|---|---:|---:|---:|---:|
| memory | 7,27 s | 7,09 s | 1 129 MiB | 1 133 MiB |
| mvstore | 8,40 s | 8,28 s | 1 094 MiB | 1 042 MiB |
| file-pool | 10,68 s | 8,17 s | 1 218 MiB | 1 046 MiB |

Je ein Aufruf mit `/usr/bin/time -l` unter macOS auf Apple Silicon inklusive
JVM-Start. Die Werte dienen der Orientierung. Aus einem Durchgang lässt
sich keine belastbare Beschleunigung ableiten.

| SDK-Messung | Zeit | Scans | Nutzlastzugriffe |
|---|---:|---:|---:|
| Einzelobjekte ohne Zusatzmodell | 52,01 ms | 5 | 1 142 |
| Einzelobjekte mit Zusatzmodell | 59,46 ms | 7 | 2 244 |
| Toleranzstufen und Nomenklatur ohne Zusatzmodelle | 291,10 ms | 17 | 13 147 |
| Nur Toleranzstufen | 504,17 ms | 19 | 14 638 |
| Nur Nomenklatur | 536,10 ms | 19 | 15 112 |
| Beide Zusatzmodelle | 551,15 ms | 20 | 15 145 |
| Vier Themen mit Bodenbedeckung und Hoheitsgrenzen ohne Zusatzmodelle | 4 823,95 ms | 47 | 30 672 |
| Alle vier Zusatzmodelle | 6 919,17 ms | 60 | 49 343 |

Die letzte Messreihe lief teilweise parallel zu Paketbau und Tests.
Besonders aussagekräftig für Wiederverwendung sind die direkten Prüfungen
von Filteraufrufen, Punktindizes und Flächenvereinigungen in den
[Integrationstests](../integration-tests/src/test/java/guru/interlis/dmav).
Für GWR zählt der Sitzungstest die Ladevorgänge der SQLite-Quelle über
beide Modelle. Eine gebundene Gemeinde wird auch bei mehreren EGIDs
nur einmal pro Sitzung gelesen.
