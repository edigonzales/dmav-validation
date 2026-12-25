# FULL-Testfälle für DMAV 1.1

Jede Regel hat einen Ordner mit zwei kleinen, eigenständigen XTF-Dateien.
Am einfachsten sieht man die beabsichtigte Änderung im direkten Vergleich.
Bei [CH031151](cases/FixpunkteKategorie3/CH031151) ändert sich nur die Höhe
eines LFP3 von `1075.184` auf `0.000`.

Im entpackten Plattformpaket lassen sich ein Paar, ein Thema oder alle
107 Paare ohne Netzwerk ausführen.

```sh
bin/dmav test CH031151
bin/dmav test Grundstuecke
bin/dmav test
```

## Einen Fall lesen oder ergänzen

1. Unter `cases/<Thema>/<Regel>` je eine `valid.xtf` und `invalid.xtf` ablegen.
   Beide sind FULL-Transfers. Gleiche TIDs erleichtern den Vergleich.
   Pro Lauf genau eine der beiden Dateien lesen.
2. In [cases.tsv](cases.tsv) eine Zeile mit fünf tabgetrennten Feldern ergänzen.
   `-` bedeutet leer. Mehrere Einträge im selben Feld durch Kommas trennen.
3. Das Paar mit `bin/dmav test <Regel>` prüfen. Im Checkout zuerst
   [installDist](../docs/entwicklung.md) ausführen und `build/install/dmav/bin/dmav` verwenden.

| Feld | Beispiel für CH031151 | Bedeutung |
|---|---|---|
| Fall | `FixpunkteKategorie3/CH031151` | Ordner unter `cases` und Kennung der Zielregel |
| Profil | `lfp3` | [INI](../config/profiles/lfp3.ini) unter `config/profiles` mit Fach- und Validierungsmodellen |
| Referenzen | `synthetic/LFP3-TS3.xtf` | Lokale Dateien relativ zu [references](references) |
| Positiv | `-` | Erwartetes Ergebnis für `valid.xtf` |
| Negativ | `ERROR:CH031151` | Erwartetes Ergebnis für `invalid.xtf` |

Die Zielregel muss in beiden Läufen tatsächlich ausgewertet werden.
`ERROR` und `WARNING` zählen einzeln, auch bei gleichen Kennungen.
So erwartet GWRB02 zwei Warnungen. CH086852 verletzt zusätzlich CH041402.
Ein Exitcode allein kann diese Fälle nicht unterscheiden.

`UNDEFINED_BY_DATA` kennzeichnet eine wegen der Eingabewerte undefinierte
Auswertung. Zum Beispiel kann bei einem Grundstück das Gesamtflächenmass
fehlen. Solche Ergebnisse stehen separat neben den Diagnosen. Zusätzliche
Meldungen, fehlender Laufzeitkontext und abgebrochene Läufe lassen den Test scheitern.

## Daten und Ausführung

Der [JUnit-Test](../integration-tests/src/test/java/guru/interlis/dmav/FullCasesTest.java)
verwendet die Validator-API und eine eigene Sitzung je Transfer. XTF und CSV
folgen als Referenzdaten auf die Primärdatei. Für CSV gilt die Konfiguration
`municipalities` aus [dmav.ini](../config/dmav.ini). Eine SQLite-Datei versorgt
das GWR-Plugin mit synthetischen Registerdaten für Gemeinde 449. Die
[Modellübersicht](../models/README.md) beschreibt `strict` und `strict-gwr`.
Im portablen `dmav-testsuite.zip` jeweils nur das passende Modellverzeichnis einbinden.

Die Regelpaare benötigen keine grossen Gemeindebestände.
`bin/dmav test --all` ergänzt die technischen Integrationstests mit
[datasets](datasets), [Mappings](mappings), [Testkatalog](ilidata.xml),
[CLI-Beispielen](examples/README.md) und verschiedenen Speichervarianten.
Das dauert mehrere Minuten.

## Herkunft

Die Fälle sind reduzierte Auszüge aus dem
[DMAV-Ausgangsbestand](https://github.com/geostandards-ch/DMAV-Testsuite/tree/be68483050bc61fa1ef79dfcbb2213ea2d05c16e)
und synthetische Gegenproben. Die [Fixpunkte](../docs/fixpunkte.md) teilen
sich kleine Toleranzflächen. Bei den [Einzelobjekten](../docs/einzelobjekte.md)
wechselt die Geometrieart. [Flächen und Grenzen](../docs/perimeter.md)
verwenden gezielt verschobene Stützpunkte. Die [Grundstücksfälle](../docs/grundstuecke.md)
enthalten auch einen Kreisbogen und eine untergegangene Fixpunktversion.
Bei den [Rohrleitungen](../docs/rohrleitungen.md) wechselt jeweils eine Höhe.

Für [Gebäudeadressen](../docs/gebaeudeadressen.md) genügen ein Gebäude und
ein vereinfachtes PLZ-Gebiet. Die Angaben zu Vauffelin stammen aus dem
Amtlichen Ortschaftenverzeichnis mit Postleitzahl und Perimeter von swisstopo.
Die Geometrie in [PLZ.xtf](references/synthetic/PLZ.xtf) ist ein Testquadrat.
Für die [Gemeindeprüfung](../docs/gemeinden.md) enthält [Sauge.csv](references/synthetic/Sauge.csv)
eine einzige Gemeinde. Alle diese Referenzen dienen nur den Testfällen.
