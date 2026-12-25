# Fixpunkte Kategorie 3 als FULL-Transfers

Der Lauf mit `strict` verwendet die lokale Topologieversion.
Die Signatur von `isInside` entspricht dem Original. Das unveränderte
Fixpunktmodell und seine [Modellabhängigkeiten](../models/README.md) stammen aus
[DMAV-Validierungsmodell, dc99b2a](https://github.com/geostandards-ch/DMAV-Validierungsmodell/tree/dc99b2ae1995aed8b53794df31d386ee72a85351/models).
`CoordSys.ili`, `Text_V2.ili` und `Units.ili` ergänzen die Abhängigkeiten aus
[refhb24](https://models.interlis.ch/refhb24/) im lokalen Spiegel
`sogis-interlis-repository`, Stand `b3cdd5ece78e6eb8d58bbafeb27979c2e15138ac`.
Die Vergleichsversion ist ilivalidator 1.15.1 mit iox-ili 1.24.6 und ili2c 5.6.9.
Der eingebettete Runner der Testsuite verwendet einen älteren Topologiestand.

## Abgleich mit den Modell-Repositories

Die folgenden sechs Dateien stimmen bis auf Zeilenenden mit den am
20. Dezember 2026 abgerufenen Veröffentlichungen überein.

| Repository | Modell | VERSION | Verwendung |
|---|---|---|---|
| [KGK](https://models.kgk-cgc.ch/ilimodels.xml) | `DMAV_FixpunkteKategorie3_Validierung_V1_1` | 2025-03-30 | 22 Regeln |
| KGK | `KGKCGC_DMAVTYM_Topologie_V1_1` | 2026-02-26 | `isInside` |
| KGK | `KGKCGC_FPDS2_V1_1` | 2025-08-14 | Import |
| [ilitools](http://models.ilitools.ch/ilimodels.xml) | `ObjectPool_V1_0` | 2025-06-25 | `allObjects`, `filter` |
| ilitools | `Math_V2_1` | 2025-05-05 | Import |
| ilitools | `Elements_V1_0` | 20251015 | Import |

Der Compiler benötigt auch die nur importierten Modelle. Die Regeln verwenden
keine Funktionen aus `Math` oder `Elements` und brauchen keine FPDS2-Objekte.
Die Tests verwenden die lokalen Modellquellen. Die Toleranzstufenflächen
müssen als Daten im geprüften Bestand oder über `--refdata` vorliegen.

## Datenherkunft

Quelle ist die [DMAV-Testsuite, be68483](https://github.com/geostandards-ch/DMAV-Testsuite/tree/be68483050bc61fa1ef79dfcbb2213ea2d05c16e/Testsuite_DMAV/DMAV_FixpunkteAVKategorie3_V1_1).
`FixpunkteKategorie3.xtf` enthält aus `DMAVTYM_Alles_V1_1.xtf` den vollständigen
Fixpunkt-Basket `1331ee4d-9b33-466e-98a1-82eb52ed9c82`. Der Header nennt
das zugehörige Fachmodell. Die [Regelpaare](../testsuite/cases/FixpunkteKategorie3)
enthalten jeweils nur einen Punkt und seine Nachführung. Die beiden
Höhenfälle ändern im Negativbeispiel genau die Höhe auf `0.000`.
Die [zugeordneten Referenzen](../testsuite/cases.tsv) sind kleine Quadrate
der jeweiligen Toleranzstufe um den LFP3 oder HFP3.

Für die Speichertests erzeugt JUnit die beiden Fehler im vollständigen
Grundbestand temporär. Die TIDs und alle anderen Attribute bleiben gleich.

`Toleranzstufen.xtf` enthält aus derselben Datei den vollständigen Basket
`b0dd459e-8e72-4df4-a341-9f407158e87a` mit zwei Nachführungen und elf Flächen.
Für die vier Kreisbögen sind die Originalwerte in der vom strengen XTF-2.4-Reader
erwarteten [Elementreihenfolge](https://github.com/edigonzales/interlis-compiler/blob/main/docs/contracts/norm-decisions.md#xtf-decision-39)
`c1, c2, a1, a2` angeordnet. Die XTF-Kopien sind eigenständige lokale FULL-Transfers.

| Fall | TID des geänderten Punkts | Erwartete Verletzung | Code mit Flächen | Code ohne Flächen |
|---|---|---|---:|---:|
| Grundbestand | – | keine | 0 | 5 |
| CH031151 | `ce59ae4d-719f-4a84-875e-8327b8173b3e` | CH031151 | 1 | 1 |
| CH033551 | `891fbd78-c4c4-4f18-b222-4ab8e43ed9a5` | CH033551 | 1 | 1 |

## Ausführung aus dem Repository

```sh
./gradlew installDist
build/install/dmav/bin/dmav validate --json --profiles testsuite/examples/local/profiles.tsv --profile lfp3 --scope 449 testsuite/datasets/FixpunkteKategorie3.xtf
```

Unter `viewConstraints` erscheinen 113 geprüfte LFP3-Höhen, eine undefinierte
LFP3-Höhe und eine geprüfte HFP3-Höhe. Die zehn räumlichen Regeln pro Klasse
ergeben 1 150 Auswertungen. Ohne Toleranzstufen nennt `unchecked` die 20 offenen
Regeln einzeln. `--partial` im allgemeinen Validator lässt die räumlichen Regeln ebenfalls offen.

[FixpunkteTest](../integration-tests/src/test/java/guru/interlis/dmav/FixpunkteTest.java)
prüft die drei FULL-Fälle mit und ohne lokale Referenzdaten in allen drei
Speichervarianten. Für die räumlichen Negativtests erhalten die beiden oben
genannten Punkte exakt die jeweiligen Genauigkeitsgrenzwerte. Die enthaltenden
TS3-Flächen werden im Test nacheinander den fünf Stufen zugewiesen. Dabei
müssen pro Stufe genau die vier zugehörigen Regeln anschlagen.

[DmavFunctionReuseTest](../integration-tests/src/test/java/guru/interlis/dmav/DmavFunctionReuseTest.java)
zählt im Grundbestand einen Populationszugriff, fünf Filterauswertungen
und drei Indexaufbauten für TS2, TS3 und TS4. TS1 und TS5 sind leer.
Die Lage- und Höhenprüfung teilen sich dieselbe Abfrage je Punkt und
Stufe. Das ergibt 345 räumliche Abfragen. Ein zweiter Lauf mit demselben
Plan und veränderter Einteilung prüft die Trennung der Sitzungen.
