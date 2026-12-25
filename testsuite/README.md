# FULL-Fälle für DMAV 1.1

Jeder Ordner unter `cases/<Thema>/<Regel>` bildet einen eigenständigen
Vergleich. Jeweils **eine** der beiden XTF-Dateien als Primärdatei öffnen.
`valid.xtf` ergibt keine Meldung, `invalid.xtf` eine Meldung zur
angegebenen Regel. Drei Grundstücksregeln verletzen zusätzlich eine Regel
des Fachmodells. CH086852 löst auch CH041402 aus, CH087252 auch CH041802
und CH087652 auch CH042202. GWRA09a verletzt zugleich CH194651. GWRC02 verletzt auch GWRC03, GWRC08 auch GWRC09. GWRB01 und GWRB02
betreffen jeweils zwei Eingänge. Alle Eingaben sind FULL-Transfers. Es gibt keinen
Initialisierungslauf und keine UPDATE-Reihenfolge. Die beiden Alternativen
verwenden zum Teil dieselben Objektidentitäten.

Die Negativfälle CH043451, CH070951, CH113051, CH160351, CH086951, CH193851,
CH194451, GWRB04, GWRB05, GWRB02, GWRC04, GWRC05, GWRC07 und GWRC13 erwarten eine
**Warnung**. Bei ihnen kann der Exitcode 0 sein. Alle übrigen Negativfälle
erwarten einen Fehler. Die Regelkennung in der Diagnose ist ausschlaggebend.

## Ausführen

Im entpackten Plattformpaket führt `bin/dmav test CH031151` das Paar,
`bin/dmav test Grundstuecke` alle elf Paare dieses Themas und `bin/dmav test`
alle 107 Paare aus. Dabei werden die kompilierten Modelle und Pläne innerhalb
des Laufs wiederverwendet. `bin/dmav test --all` ergänzt die technischen
Integrationstests einschliesslich separater CLI-Prozesse für die
Speichervarianten und kann mehrere Minuten dauern. Unbekannte Kennungen
führen zu einem Fehler. Die Erwartungen stehen in JUnit.

Für andere Validatorprojekte enthält `dmav-testsuite.zip` dieselben Daten
und aufgelösten Modellverzeichnisse. Pro Lauf genau **ein** Verzeichnis
als Modellrepository verwenden. Die [Modellübersicht](../models/README.md)
nennt die aktiven Zusatzmodelle. Funktionen und Geometriedienste stellt
der jeweilige Validator bereit. Unter `references` und `datasets` liegen
die zusätzlichen Eingaben. Die folgenden Pfade gelten relativ zu `testsuite`.

| Fall | Benötigte Referenzen |
|---|---|
| Fixpunkte CH031151, CH033551 | `datasets/Toleranzstufen.xtf` |
| Übrige Fixpunkte | `reference.xtf` im Fallordner mit der passenden Toleranzstufe |
| CH043452, CH054351 | `references/synthetic/Testfixpunkte.xtf`, `datasets/FixpunkteKategorie3.xtf`, `references/synthetic/LandUndGrenzpunkt.xtf` |
| Übrige Einzelobjekte ohne GWR | Keine |
| Toleranzstufen, Nomenklatur, übrige Bodenbedeckung | `references/synthetic/Liegenschaft.xtf` |
| HoheitsgrenzenAV | `references/dmav/Grundstuecke.xtf` und [BFS-CSV](references/bfs/municipalities.csv) über [municipalities.ini](municipalities.ini) für [CH112352](../docs/gemeinden.md) |
| CH086951 | `references/synthetic/GrundstueckeLFP3.xtf` |
| CH087251, CH087252, CH087351 | `references/synthetic/GrundstueckeLFP3.xtf` und `references/synthetic/Testfixpunkte.xtf` |
| Übrige Grundstücksfälle | Keine |
| Rohrleitungen | Keine |
| Gebäudeadressen | `datasets/Bodenbedeckung.xtf` und `references/swisstopo/OfficialIndexOfLocalities_449.xtf` |
| Zehn zusätzliche GWR-Fälle der Gebäudeadressen | Wie Gebäudeadressen, dazu strict-gwr, Gemeinde 449 und `references/gwr/address-cases.sqlite`. Für den grossen Adressbasket stattdessen `references/gwr/addresses.sqlite` verwenden. Beide Register sind synthetisch. |
| GWRC02a, GWRC02c | Profil strict-gwr, Gemeinde 449, `references/gwr/buildings.sqlite`. Für GWRC02a bei gleichzeitiger Perimeterprüfung zusätzlich `references/synthetic/Liegenschaft.xtf` |

Der SDK-Test verwendet zuerst `mapping.xtf` aus dem Fallordner, sonst
`mappings/<Thema>.xtf`, sofern vorhanden. Die isolierten Tests GWRC02a und GWRC02c verwenden
ausschliesslich die SQLite-Referenz. Referenzen werden nach der Primärdatei
und vor dem Sitzungsabschluss gelesen. Der [Testkatalog](ilidata.xml) und
die [ausführbaren INI-Beispiele](examples/README.md) können separat
verwendet werden.

```sh
bin/dmav validate --refmapping testsuite/cases/Einzelobjekte/CH054351/mapping.xtf \
  testsuite/cases/Einzelobjekte/CH054351/invalid.xtf
```

Beispiel für die gezielte Nachprüfung einer Verletzung aus dem Paketverzeichnis

```sh
bin/dmav validate --json --refdata testsuite/datasets/Toleranzstufen.xtf \
  testsuite/cases/FixpunkteKategorie3/CH031151/invalid.xtf
```

Die 107 Paare enthalten Auszüge mit ihren Nachführungen, vollständige Baskets
oder gezielt konstruierte Geometrien. Bei den Fixpunkten variieren Höhe,
Genauigkeit und zugehörige Toleranzstufe. Bei den Einzelobjekten wechseln
Objektart und Geometrie. Die Flächenvergleiche prüfen Abweichungen über
der Toleranz, die Grenzvergleiche verschobene Stützpunkte. GWRC02a und GWRC02c
verwenden bewusst eine EGID aus einer anderen Gemeinde.
Die zwölf regulären [Gebäudeadressenpaare](../docs/gebaeudeadressen.md) verwenden
vollständige Auszüge mit Lokalisation und Nachführungen. Quelle der sechs
Ortschaften- und PLZ-Objekte ist das Bundesamt für Landestopografie swisstopo,
Amtliches Ortschaftenverzeichnis mit Postleitzahl und Perimeter.
Die beiden [Rohrleitungspaare](../docs/rohrleitungen.md) ergänzen den
lokalen Basket um Höhen. Die Negativfälle setzen jeweils nur eine Höhe
auf null. Beim Messpunkt bleiben Genauigkeit und Zuverlässigkeit gesetzt.
Die elf [Grundstückspaare](../docs/grundstuecke.md) sind synthetisch und
haben pro Paar dieselben Objektkennungen. Der Bogen in CH086951 prüft
die Behandlung des Hilfspunkts. In CH087351 liegt der unzulässige
Stützpunkt auf einer untergegangenen Fixpunktversion.
Die [Fixpunkte](../docs/fixpunkte.md), [Einzelobjekte](../docs/einzelobjekte.md)
und [Flächen und Grenzen](../docs/perimeter.md) dokumentieren die Überführung
des [Ausgangsbestands](https://github.com/geostandards-ch/DMAV-Testsuite/tree/be68483050bc61fa1ef79dfcbb2213ea2d05c16e)
in strenges XTF 2.4. Synthetische Ergänzungen dienen ausschliesslich den
jeweiligen Gegenproben. Sie werden nie automatisch in Prüfdaten eingeblendet.
