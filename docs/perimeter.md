# Perimeter, Bodenbedeckung und Hoheitsgrenzen prüfen

Die vier [KGK-Validierungsmodelle](https://github.com/geostandards-ch/DMAV-Validierungsmodell/tree/dc99b2ae1995aed8b53794df31d386ee72a85351/models)
in `models/upstream/dmav` sind unverändert. Die Dateien stimmen mit den Prüfsummen des KGK-Index für Version
`2025-03-30` überein.

| Regel | Auswahl der Primärflächen | Vergleich |
|---|---:|---|
| [CH160351](../models/upstream/dmav/DMAV_Toleranzstufen_Validierung_V1_1.ili) | 11 Toleranzstufen | 1 SET-Prüfung |
| [CH070951](../models/upstream/dmav/DMAV_Nomenklatur_Validierung_V1_1.ili) | 169 Flurnamen | 1 SET-Prüfung |
| [CH043451](../models/upstream/dmav/DMAV_Bodenbedeckung_Validierung_V1_1.ili) | 1 525 reale Bodenbedeckungsflächen | 1 SET-Prüfung |
| [CH113051](../models/upstream/dmav/DMAV_HoheitsgrenzenAV_Validierung_V1_0.ili) | 1 entstandene Gemeindegrenze ohne Untergang | 1 SET-Prüfung |

Alle vier Regeln vergleichen die vereinigte Fläche mit derjenigen der 1 457 ausgewählten
Liegenschaften. Das Grundstück einer weiteren Liegenschaft besitzt einen Untergang.
Der Vergleich prüft die Überdeckung in beiden Richtungen mit 0,002 m Toleranz.

## Toleranzstufen und Nomenklatur offline ausführen

```sh
./gradlew installDist
build/install/dmav/validator/bin/interlis-validator --offline --repository build/install/dmav/models/strict --plugin build/install/dmav/plugins/dmav-topology.jar --data-repository config --config testsuite/municipalities.ini --json --refdata testsuite/references/dmav/Grundstuecke.xtf testsuite/datasets/Toleranzstufen.xtf testsuite/datasets/Nomenklatur.xtf
```

Das Profil `strict` verwendet die [lokale Topologievariante](../models/local/KGKCGC_DMAVTYM_Topologie_V1_1.ili)
mit dem von den Validierungsmodellen importierten Namen und der Version
`2026-02-26-interlis-java.1`. Gegenüber dem
[Original](../models/upstream/kgk/KGKCGC_DMAVTYM_Topologie_V1_1.ili)
ändern sich nur die beiden Mengenparameter von `isGeometrySpatiallyEqual` sowie die
Kennzeichnung der lokalen Quelle. Die Variante akzeptiert `OBJECTS OF ANYCLASS` für
`ALL` und `BAG OF ANYSTRUCTURE` für die ObjectPool-Auswahl. Das Topologie-Plugin
registriert auch `isInside`, `pointInPoints` und `coversWithTolerance` für diese Version. Das Original bleibt separat im
Profil `original`. Dort weist der strenge Compiler alle vier
Aufrufe an der Stelle von `ALL` mit `ILI-SEM-0005` zurück.

## Bodenbedeckung und Hoheitsgrenzen

Der Vergleich verwendet lokale Dateien aus dem Projektordner.

```sh
./gradlew installDist
build/install/dmav/validator/bin/interlis-validator --offline --repository build/install/dmav/models/strict --plugin build/install/dmav/plugins/dmav-topology.jar --data-repository config --config testsuite/municipalities.ini --json --refdata testsuite/references/dmav/Grundstuecke.xtf --refdata testsuite/datasets/FixpunkteKategorie3.xtf testsuite/datasets/Bodenbedeckung.xtf testsuite/datasets/HoheitsgrenzenAV.xtf
```

Der lokale Bestand ergibt 5 417 Primärobjekte und keine Verletzung.
Nur CH043452 bleibt für 3 861 Messpunkte mit `MISSING_RUNTIME_CONTEXT`
offen. Daher liefert dieser Lauf Exitcode 5. Für die Hoheitsgrenzen
benötigt [CH112352](gemeinden.md) zusätzlich das Gemeindeverzeichnis.
Der separate Lauf nur mit Hoheitsgrenzen, Grundstücken und BFS-Auszug liefert Exitcode 0.

- CH043453 verlangt bei realen Gebäuden eine EGID. GWRA09 prüft die
  Eindeutigkeit über alle Gebäude einschliesslich der sieben projektierten.
  Beide Regeln sehen 1 532 Zeilen, davon 856 reale Gebäude.
- CH043452 und die Einzelobjektregel CH054351 prüfen dieselben Punktmengen.
  Die 114 LFP3 und 9 633 Grenzpunkte enthalten hier keine Treffer. Eine
  bereits nachgewiesene Kollision liefert auch bei fehlenden weiteren
  Beständen eine Verletzung und Exitcode 1. Echte LFP1- und FPDS2-Daten
  fehlen im Grundbestand. Die synthetischen [Testfixpunkte](../testsuite/references/synthetic/Testfixpunkte.xtf)
  dienen der [kleinen Gegenprobe](../testsuite/datasets/GebaeudeUndMesspunkte.xtf) und den beiden isolierten Messpunktfällen.
  Sie prüfen unter anderem die Selektion aktiver Fixpunktversionen.
- CH120153 findet alle 122 Bezirkssegmente in umgekehrter Richtung im
  Gemeindering. CH130153 findet alle 37 Kantonssegmente im Bezirksabschnitt.
  Beide Funktionen vergleichen die ursprünglichen Segmente mit 2 mm
  Toleranz je Achse.
- CH080801 und CH031101 prüfen die ausgewählten Flächen in den Views
  der Fachmodelle auf Überlappungen. CH030701 bis CH030703 prüfen
  optionale Linien einer Gemeindegrenze exakt. Im Grundbestand fehlen
  diese Linien. Die [Gegenproben](../integration-tests/src/test/java/guru/interlis/dmav/LandCoverAndBoundariesTest.java)
  ergänzen gültige und abweichende Verläufe.

## Lokale FULL-Daten

Quelle ist `DMAVTYM_Alles_V1_1.xtf` aus der
[DMAV-Testsuite, be68483](https://github.com/geostandards-ch/DMAV-Testsuite/tree/be68483050bc61fa1ef79dfcbb2213ea2d05c16e/Testsuite_DMAV/DMAV_FixpunkteAVKategorie3_V1_1).
Die Kopien behalten die vollständigen Basket mit BID, TIDs, Beziehungen und Koordinaten.
Die Header nennen jeweils das transferierte Fachmodell.

| Datei | Objekte | Anpassungen an die strenge XTF-2.4-Darstellung |
|---|---:|---|
| [Toleranzstufen](../testsuite/datasets/Toleranzstufen.xtf) | 13 | 4 Kreisbögen mit `c1, c2, a1, a2` |
| [Nomenklatur](../testsuite/datasets/Nomenklatur.xtf) | 177 | 130 Kreisbögen mit derselben Reihenfolge |
| [Grundstücke](../testsuite/references/dmav/Grundstuecke.xtf) | 12 582 | 940 Kreisbögen und drei gruppierte Textpositionen in einzelne Attributvorkommen aufgeteilt |
| [Bodenbedeckung](../testsuite/datasets/Bodenbedeckung.xtf) | 5 412 | 3 783 Kreisbögen umgeordnet, vier gruppierte Objektnummern und zwei gruppierte Objektnamen aufgeteilt, Klassenname ohne redundantes Topicpräfix |
| [Hoheitsgrenzen](../testsuite/datasets/HoheitsgrenzenAV.xtf) | 5 | 4 Kreisbögen umgeordnet |

## Ergebnisse und Grenzen für Toleranzstufen und Nomenklatur

Im Grundbestand erhalten beide Regeln je einmal `CHECKED`. Die 190 Primärobjekte
werden geprüft, der Grundstücksbestand liefert die Referenz. Fehlt er, bleiben
beide Regeln offen. Eine nicht auflösbare Grundstücksrolle verhindert ebenfalls
eine abschliessende Prüfung. Beide Fälle liefern hier Exitcode 5.

Bei 10 mm seitlichem Versatz einer der Primärflächenmengen entsteht für die
betroffene Regel eine einzige Warnung mit geometrischem Nachweis. Der Exitcode
bleibt bei einer vollständigen Prüfung ohne Fehler 0. Die Referenz ilivalidator
1.15.1 mit iox-ili 1.24.6 wiederholt diese Warnung für jedes ausgewählte Objekt.

Exakt verschobene Testquadrate bestehen bei 1 und 2 mm und verletzen die Regel
bei 3 mm. Beim realen Bestand mit genau 2 mm Ostversatz ergibt die
Referenzimplementierung Warnungen. Unser Verfahren konnte bei dieser Gegenprobe
die Überschreitung an den Originalstützpunkten nicht bestätigen und die
gegenseitige Überdeckung auch nach Verfeinerung nicht sichern. Beide Regeln
bleiben dann als `UNSUPPORTED_VALUE` offen.

[Integrationstests](../integration-tests/src/test/java/guru/interlis/dmav/DmavPerimeterTest.java)
prüfen auch die gemeinsame Vorbereitung, Sitzungsisolation und die drei
Speichervarianten. Die [Messanleitung](../benchmarks/README.md)
beschreibt den Vergleich der vier Validierungspläne.

Messanleitung und Vergleichswerte stehen bei den [Benchmarks](../benchmarks/README.md).

## Gemeinsamer Offline-Lauf

Für einen Lauf mit den sechs Validierungsmodellen lassen sich die
vorstehenden Dateien mit den Fixpunkten Kategorie 3 und der lokalen
Einzelobjekte-Variante kombinieren. Der Fixpunkt-Basket und die
Toleranzstufen sind dabei Primärdaten. Die Grundstücke bleiben Referenz.

```sh
./gradlew installDist
build/install/dmav/validator/bin/interlis-validator --offline --repository build/install/dmav/models/strict --plugin build/install/dmav/plugins/dmav-topology.jar --data-repository config --config testsuite/municipalities.ini --json --refdata testsuite/references/dmav/Grundstuecke.xtf testsuite/datasets/FixpunkteKategorie3.xtf testsuite/datasets/Toleranzstufen.xtf testsuite/datasets/Nomenklatur.xtf testsuite/datasets/Einzelobjekte.xtf testsuite/datasets/Bodenbedeckung.xtf testsuite/datasets/HoheitsgrenzenAV.xtf
```

Ergebnis mit 6 848 Primärobjekten und 69 Zusatzregeln. Keine Verletzung,
Exitcode 5. Unter `unchecked` stehen CH043452 und CH054351 mit 3 861
und 436 Messpunkten. Bei CH031151 fehlt einem LFP3 die Höhe.
`UNDEFINED_BY_DATA` bezeichnet dort den fachlich undefinierten Wert.
