# Grundstücke

Das Profil `strict` verwendet die [veröffentlichten elf Regeln](../models/upstream/dmav/DMAV_Grundstuecke_Validierung_V1_1.ili).
Das [Fachmodell](../models/upstream/dmav/DMAV_Grundstuecke_V1_1.ili) und die
Validierungsquelle bleiben unverändert. Im entpackten Paket oder nach
`./gradlew installDist` im Ordner `build/install/dmav` ausführen.

```sh
bin/dmav test Grundstuecke
bin/dmav validate --profiles testsuite/examples/local/profiles.tsv --profile gs --scope 449 \
  testsuite/references/dmav/Grundstuecke.xtf
```

Das [Mapping](../testsuite/mappings/Grundstuecke-449.xtf) lädt den lokalen
Fixpunktbestand der Kategorie 3. Im [technischen Vergleichslauf](cli.md#grundbestand)
sind beide Dateien Primärdaten. Pro Lauf wird jede Datei einmal gelesen.

## Ergebnis im Grundbestand

| Regel | Gegenprobe |
|---|---|
| CH085554, CH085551 | Alle 1 468 EGRID erfüllen beide Bedingungen. |
| CH085952 | Grundstück 39 hat 15 + 1 867 = 1 882 m², Grundstück 156 hat 279 + 1 096 = 1 375 m². Bei den übrigen 1 466 ist das Gesamtflächenmass undefiniert. |
| CH086851, CH086852 | 1 458 Liegenschaften. Die Eindeutigkeit betrifft die definierten Teilnummern. |
| CH087251, CH087252 | Zwölf selbständige und dauernde Rechte. |
| CH087651, CH087652 | Kein Bergwerk im Grundbestand. Beide Regeln haben eigene FULL-Paare. |
| CH086951 | Alle 1 458 Liegenschaften bestehen die Prüfung gegen 9 633 Grenzpunkte und 114 LFP3. Eine Abweichung erzeugt eine Warnung. |
| CH087351 | Zwölf Rechte bleiben wegen fehlender LFP1 und FPDS2 als `MISSING_RUNTIME_CONTEXT` offen. |

Der Lauf endet ohne Verletzungen mit Code 5. `UNDEFINED_BY_DATA` bei CH085952
ist dagegen ein zulässiges Ergebnis. Die [synthetischen Fixpunkte](../testsuite/references/synthetic/Testfixpunkte.xtf)
dienen ausschliesslich den Tests. CH087351 berücksichtigt nur FPDS2-Versionen
ohne `UntergegangenAm`. Der Negativfall benötigt die Koordinate einer
untergegangenen Version und liefert Code 1.

CH085554 prüft das erste Zeichen der ganzen EGRID. Eine Null direkt nach
`CH` bleibt zulässig. Die Prüfziffer in CH085551 ergibt sich aus den zehn
Ziffern nach dem Präfix und dem Rest bei Division durch 97. Die beiden
Textgrenzen sind nullbasiert, die obere Grenze ist exklusiv.

## Funktionsbindung

`Math_V2_1.sum` bindet die drei Rollenpfade einmal je Aufrufstelle.
Die Summen entstehen pro Grundstück. Leere Rollen erhalten über
`Elements_V1_0.coalesceN` den Wert 0. Nicht auflösbare Beziehungen dürfen
diesen Ersatzwert nicht auslösen.

Das Original von `valuesOfPathAnyStructure` deklariert ein BAG von Strukturen.
Eine Koordinate ist ein eigener Werttyp. Die [lokale Deklaration](../models/local/Elements_V1_0.ili)
liefert pro definierter Koordinate eine Struktur mit dem Feld `Value`.
`concat` erhält alle Vorkommen. Erst `pointInPoints` bildet eine Menge aus
den XY-Werten. Der Index erfasst die Start- und Endpunkte aller Segmente
der Aussen- und Innenringe. Der Zwischenpunkt eines Kreisbogens bestimmt
die Krümmung und gehört nicht zum Vergleich.

Der [SDK-Test](../integration-tests/src/test/java/guru/interlis/dmav/ParcelTest.java)
prüft getrennte Sitzungen mit demselben Plan. Mit synthetischen LFP1 und
FPDS2 entstehen zwei Indizes für 9 747 und 9 749 Positionen. Die zweite
Sitzung ohne diese Ergänzungen baut nur den ersten Index neu auf.
Die [Messung](../benchmarks/README.md#grundstücke) vergleicht vier Stufen.
