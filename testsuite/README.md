# FULL-Fälle für DMAV 1.1

Jeder Ordner unter `cases/<Thema>/<Regel>` bildet einen eigenständigen
Vergleich. Jeweils **eine** der beiden XTF-Dateien als Primärdatei öffnen.
`valid.xtf` ergibt keine Meldung, `invalid.xtf` genau eine Meldung zur
angegebenen Regel. Alle Eingaben sind FULL-Transfers. Es gibt keinen
Initialisierungslauf und keine UPDATE-Reihenfolge. Die beiden Alternativen
verwenden zum Teil dieselben Objektidentitäten.

Die Negativfälle CH043451, CH070951, CH113051 und CH160351 erwarten eine
**Warnung**. Bei ihnen kann der Exitcode 0 sein. Alle übrigen Negativfälle
erwarten einen Fehler. Die Regelkennung in der Diagnose ist ausschlaggebend.

## Ausführen

Im entpackten Plattformpaket führt `bin/dmav test CH031151` das Paar,
`bin/dmav test Einzelobjekte` alle Paare dieses Themas und `bin/dmav test`
alle 71 Paare aus. Dabei werden die kompilierten Modelle und Pläne innerhalb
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
| HoheitsgrenzenAV | `references/dmav/Grundstuecke.xtf` |
| GWRC02a, GWRC02c | Profil strict-gwr, Gemeinde 449, `references/gwr/buildings.sqlite`. Für GWRC02a bei gleichzeitiger Perimeterprüfung zusätzlich `references/synthetic/Liegenschaft.xtf` |

Der SDK-Test verwendet zuerst `mapping.xtf` aus dem Fallordner, sonst
`mappings/<Thema>.xtf`, sofern vorhanden. Die isolierten GWR-Tests verwenden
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

Die 71 Paare enthalten Auszüge mit ihren Nachführungen, vollständige Baskets
oder gezielt konstruierte Geometrien. Bei den Fixpunkten variieren Höhe,
Genauigkeit und zugehörige Toleranzstufe. Bei den Einzelobjekten wechseln
Objektart und Geometrie. Die Flächenvergleiche prüfen Abweichungen über
der Toleranz, die Grenzvergleiche verschobene Stützpunkte. Die GWR-Paare
verwenden bewusst eine EGID aus einer anderen Gemeinde.
Die [Fixpunkte](../docs/fixpunkte.md), [Einzelobjekte](../docs/einzelobjekte.md)
und [Flächen und Grenzen](../docs/perimeter.md) dokumentieren die Überführung
des [Ausgangsbestands](https://github.com/geostandards-ch/DMAV-Testsuite/tree/be68483050bc61fa1ef79dfcbb2213ea2d05c16e)
in strenges XTF 2.4. Synthetische Ergänzungen dienen ausschliesslich den
jeweiligen Gegenproben. Sie werden nie automatisch in Prüfdaten eingeblendet.
