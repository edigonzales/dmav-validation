# Validierung messen

Nach dem [Build des Validators](../docs/entwicklung.md) im DMAV-Projekt starten.

```sh
./gradlew benchmark
./gradlew benchmark -Pdataset=--perimeter
./gradlew benchmark -Pdataset=--land-cover
./gradlew benchmark -Pdataset=--parcels
./gradlew benchmark -Pdataset=--municipalities
```

Der [SDK-Vergleich](DmavBenchmark.java) verwendet Java 25 mit 512 MiB Heap (Gemeinden bis 1 536 MiB) und
den In-Memory-Speicher. Modellkompilation, Planung und das Laden der XTF-Bytes
liegen ausserhalb der Zeitmessung. Die Messung beginnt mit dem Anlegen der
Sitzung und umfasst Dekodierung und Validierung. Die Reihenfolge der Pläne
wechselt pro Runde. Die Messung für Einzelobjekte verwendet 5 Aufwärmrunden und 9 Messrunden,
die für den Perimeter und Grundstücke 3 und 7, die für Bodenbedeckung 2 und 3. Laufzeit und Allokationen sind Mediane.
Die allokierten Bytes des aufrufenden Threads sind kein Spitzenwert für
den belegten Heap. Gespeicherte Bytes, Scans und Nutzlastzugriffe stammen
aus dem ersten Messdurchgang. Jeder Durchgang prüft auch das fachliche Ergebnis.

## Gebäudeadressen

```sh
./gradlew --include-build ../interlis-compiler --include-build ../interlis-validator benchmark -Pdataset=--addresses
```

Lokale Messung vom 23. Dezember 2026, macOS ARM64, drei Aufwärm- und
sieben Messrunden. Alle drei Pläne lesen denselben Adressbasket, die
Bodenbedeckung und den Ortschaftenauszug mit sechs Objekten.

| Plan | Zeit (ms) | Allokationen (MB) | Gespeichert (Bytes) | Scans | Nutzlastzugriffe |
|---|---:|---:|---:|---:|---:|
| Fachmodell | 148,66 | 391,55 | 13 394 529 | 10 | 6 493 |
| Mit zwölf Zusatzregeln | 246,21 | 875,81 | 13 671 137 | 13 | 13 555 |
| Mit 22 Zusatzregeln und synthetischer SQLite-Datei | 351,42 | 1 411,00 | 13 671 137 | 15 | 18 247 |

Pro Sitzung mit Zusatzmodell entstanden ein PLZ-Index, 925 Punktabfragen,
1 597 Kandidaten und drei exakt vorbereitete PLZ-Geometrien. Die View
ermittelt die Referenz für alle 925 Eingänge. GWRB05 vergleicht die 916
realen Eingänge. Der Benchmark prüft 11 100 bestimmte Auswertungen mit
`strict` und 19 426 mit `strict-gwr`. Neun zusätzliche Regeln laufen pro
Eingang, GWRC04 einmal für die gesamte Menge. Die zusätzliche View verwendet
dieselben räumlichen Ergebnisse. Die Spalte «Gespeichert» misst den
Datensatzspeicher ohne Java-Indizes. Die Allokationen sind kumuliert,
der Spitzenbedarf lässt sich daraus nicht ablesen.

Der [Sitzungstest](../integration-tests/src/test/java/guru/interlis/dmav/GwrAddressTest.java)
zählt Zugriffe auf das synthetische Register. Für 925 passende Eingänge genügt
eine Gemeindeabfrage. Bei Abweichungen können zusätzliche EGID- und PLZ-Abfragen
anfallen. Die Messung umfasst keine schweizweite GWR-Datenbank.

Eine separate CLI-Gegenprobe mit dem lokal vorhandenen schweizweiten
[Ortschaftenverzeichnis](../docs/gebaeudeadressen.md#herkunft-und-ergebnisse)
(382 750 705 Bytes), `file-pool` und 512 MiB Java-Heap lieferte dieselben
Regelergebnisse. Ein Kaltstart des Prozesses einschliesslich Modellplanung
und Einlesen dauerte 7,23 s bei 494 092 288 Bytes maximalem RSS.
Diese Einzelmessung bei parallel laufenden Tests ist kein Zeitgrenzwert.
Der Index wird für jede Sitzung neu aufgebaut.

## Rohrleitungen

```sh
./gradlew --include-build ../interlis-compiler --include-build ../interlis-validator benchmark -Pdataset=--pipelines
./gradlew --include-build ../interlis-compiler --include-build ../interlis-validator benchmark -Pdataset=--pipelines-mixed
```

Beide Pläne lesen dieselben Primärdaten. Nur der zweite aktiviert CH092551
und CH101503. Die kleinen Läufe verwenden 7 Aufwärm- und 13 Messrunden.
Der Gesamtbestand verwendet 2 und 3. Der Benchmark prüft die Zahl der
Objekte, die Ergebnisse beider Regeln und die Abwesenheit von Diagnosen.

Lokale Messung vom 22. Dezember 2026 auf macOS ARM64. Die Allokationen
sind in dezimalen MB angegeben. Die Werte stehen jeweils in der Reihenfolge
ohne und mit den zwei Zusatzregeln.

| Primärdaten | Zeit (ms) | Allokationen (MB) | Nutzlastzugriffe |
|---|---:|---:|---:|
| Originalbasket, 5 Objekte | 4,44 / 5,18 | 1,12 / 1,19 | 11 / 14 |
| 5 000 Punkte an einem Leitungsobjekt | 24,57 / 33,34 | 70,74 / 100,68 | 11 / 14 |
| 5 000 Punkte an 5 000 Leitungsobjekten | 131,84 / 142,62 | 367,94 / 423,06 | 10 009 / 15 011 |
| Gesamtbestand mit 19 435 Objekten | 6 781,83 / 7 321,24 | 17 579,58 / 17 589,61 | 120 867 / 120 870 |

Im Gesamtbestand betrug der Zeitunterschied rund 8 %. Drei Messrunden
reichen nicht aus, um ihn verlässlich den zwei Regeln zuzuordnen.
Die Zahl der Nutzlastzugriffe stieg um drei, wie beim Originalbasket allein.

Die beiden Views benötigen in allen vier Fällen zwei zusätzliche Scans.
Die gespeicherte Datenmenge bleibt gleich. Weitere Punkte desselben
Leitungsobjekts verursachen keine zusätzlichen Nutzlastzugriffe.
Zum Vergleich ergab derselbe Versuch mit aktivierten Regeln und dem
vorherigen lokalen Validator-Snapshot ohne Strukturpfade 33,90 ms und
104,24 MB bei einem Besitzer sowie 142,24 ms und 425,95 MB bei 5 000.
Die Allokationen sanken in beiden Lastfällen. Aus den kleinen Zeitdifferenzen
zwischen den Validatorständen lässt sich kein Geschwindigkeitsgewinn ableiten.

## Grundstücke

`./gradlew benchmark -Pdataset=--parcels` liest in jeder Stufe dieselben
12 582 Primärobjekte und 119 Referenzobjekte aus dem LFP3-Bestand.
Nach drei Aufwärmrunden folgen sieben Messrunden. Die Zwischenstufen
lassen die noch fehlenden Funktionsbindungen offen. Der Benchmark prüft
auch die erwartete Anzahl der offenen und bestimmten Auswertungen.

| Aktivierte Prüfungen | Median | Allokationen des Threads | Gespeicherte Bytes | Scans | Nutzlastzugriffe |
|---|---:|---:|---:|---:|---:|
| Fachmodell | 829,60 ms | 2 950 487 992 | 21 055 586 | 24 | 73 492 |
| Zusätzlich Teilnummern | 900,85 ms | 3 280 802 648 | 21 056 054 | 27 | 77 908 |
| Dazu EGRID und Flächensummen | 958,35 ms | 3 328 724 952 | 21 056 054 | 27 | 79 378 |
| Alle elf Zusatzregeln | 944,52 ms | 3 415 860 576 | 21 056 054 | 29 | 90 595 |

Lokaler Lauf vom 22. Dezember 2026 mit Java 25 und 512 MiB Heap.
Alle elf Regeln kosteten im Median rund 14 % zusätzliche Zeit und
16 % zusätzliche Allokationen gegenüber dem Fachmodell. Die Differenz
zwischen den letzten beiden Zeiten erlaubt keine Aussage über den
Zeitbedarf der Topologie allein. Die Summen benötigen 1 470 zusätzliche
Nutzlastzugriffe und keinen weiteren Scan. Die Punktprüfung ergänzt
zwei Scans. Der [Sitzungstest](../integration-tests/src/test/java/guru/interlis/dmav/ParcelTest.java)
prüft, dass die 1 458 Liegenschaften einen gemeinsamen Index mit 9 747
Positionen verwenden. Die [Ergebnisse](../docs/grundstuecke.md) erläutern
die zwölf offenen Prüfungen für selbständige und dauernde Rechte.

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
## Gemeinden

`--municipalities` misst die Hoheitsgrenzen mit dem Fachmodell allein und
mit CH112352. Die [BFS-Datei](../docs/gemeinden.md) wird vor der Messung für
den Vergleich einmal per XTF-Writer in ein inhaltsgleiches XTF umgewandelt.
Beide Varianten lesen und indexieren die Referenzen pro Sitzung neu.
Die synthetische [Abfrage](Lookup.ili) wiederholt numerische Codes mit
jeweils anderem Namen. Jede Abfrage muss genau eine Zeile treffen.

Lokaler Java-25-Lauf im Arbeitsspeicher. Median aus neun Durchläufen nach
vier Aufwärmrunden, für die synthetischen Daten aus drei nach einer.
Die Allokation summiert zugewiesene Bytes des ausführenden Threads.
Sie misst keine maximale Heap-Belegung.

| Eingabe | ms | Allokation in MB | Speicherinhalt in Byte | Scans | Objektzugriffe |
|---|---:|---:|---:|---:|---:|
| Fachmodell | 5,04 | 2,84 | 42 640 | 22 | 23 |
| CH112352 mit CSV | 15,66 | 30,96 | 402 317 | 24 | 4 584 |
| CH112352 mit XTF | 24,09 | 34,79 | 402 318 | 24 | 4 584 |
| 100 000 Referenzen, 1 Anfrage | 295,14 | 729,49 | 13 954 577 | 2 | 100 001 |
| 100 000 Referenzen, 100 000 Anfragen | 591,73 | 1 594,74 | 26 308 770 | 2 | 200 000 |

Eine separate Gegenprobe verglich nur die Feldzerlegung mit
`iox-ili` (`8e966a08`, Methode `CsvReader.readValues`). Über die UTF-8-Bytes
des BFS-Auszuges im Speicher, einschliesslich aller Spalten, ergab sich
für 2 281 Zeilen derselbe Hash der Feldlisten. Median aus 51 Läufen nach
35 Aufwärmrunden, abwechselnd gemessen. Die Ursprungsversion benötigte
0,91 ms und 1 367 144 zugewiesene Byte, die angepasste 0,78 ms und
914 816 Byte. Die Zahlen hängen von JVM und Systemlast ab.
