# DMAV-Einzelobjekte mit elementCount

Die lokale Variante [DMAV_Einzelobjekte_Validierung_ElementCount_V1_1](../models/local/DMAV_Einzelobjekte_Validierung_ElementCount_V1_1.ili)
prüft die zulässigen Geometriearten für Einzelobjekte. Sie verwendet
`INTERLIS.elementCount` an den 81 Stellen, an denen das
[KGK-Original](../models/upstream/dmav/DMAV_Einzelobjekte_Validierung_V1_1.ili) mit
`objectCount` auf Struktur-BAGs zugreift. Die lokale Herausgeberangabe,
der Modellname und die Version `2026-12-20-elementCount` kennzeichnen
die Variante. CH-Kennungen, Meldungen und Bedingungen bleiben erhalten.

## Offline aus dem Projektverzeichnis ausführen

```sh
./gradlew installDist
build/install/dmav/bin/dmav validate --json testsuite/datasets/Einzelobjekte.xtf
```

Das Profil enthält die gemeinsamen [Abhängigkeiten](fixpunkte.md).
Die Prüfung benötigt keine weiteren Datenlieferungen für die 37 lokalen Regeln.

| Gegenstand | Erwartetes Ergebnis |
|---|---|
| `v_Einzelobjekt` | 37 Regeln für je 666 Objekte, insgesamt 24 642 Auswertungen mit `CHECKED` |
| `CH090701` im Fachmodell | 666 bestimmte Prüfungen auf mindestens ein Geometrieelement |
| `v_Messpunkt.CH054351` | 436 ungeprüfte Messpunkte, ein Eintrag unter `unchecked` |
| Grundbestand | Keine Verletzung, Exitcode 5 |
| Quelle als Rinnsal deklariert | `CH051151` für das Punktobjekt, Exitcode 1 |

`CH054351` benötigt `KGKCGC_DMAVTYM_Topologie_V1_1.pointInPoints`,
den Filter `NOT(DEFINED(UntergegangenAm))` und Bestände für Grenzpunkte,
LFP3, LFP1 und FPDS2. Die Funktionsbindung ist vorhanden.
Bei fehlenden Beständen meldet die CLI `MISSING_RUNTIME_CONTEXT`.
Bei gemeinsamer Prüfung mit der [Bodenbedeckung](perimeter.md#bodenbedeckung-und-hoheitsgrenzen)
nutzen die Messpunktregeln dieselben Referenzindizes.
Der Pilot beschafft keine Daten. Das [Originalmodell](https://github.com/geostandards-ch/DMAV-Validierungsmodell/blob/dc99b2ae1995aed8b53794df31d386ee72a85351/models/DMAV_Einzelobjekte_Validierung_V1_1.ili)
bleibt als strenger Compiler-Test mit 81 Typfehlern erhalten.

## Datenherkunft und Gegenproben

`Einzelobjekte.xtf` enthält den vollständigen Basket
`39aa2dfa-85b8-43f7-b7a4-58ec8a748e6e` aus `DMAVTYM_Alles_V1_1.xtf` der
[DMAV-Testsuite, be68483](https://github.com/geostandards-ch/DMAV-Testsuite/tree/be68483050bc61fa1ef79dfcbb2213ea2d05c16e/Testsuite_DMAV/DMAV_FixpunkteAVKategorie3_V1_1).
Der Header nennt das Fachmodell. 20 Nachführungen, 666 Einzelobjekte
und 436 Messpunkte behalten ihre TIDs, Werte und Reihenfolge.

Für den strengen Reader stehen bei 17 [Kreisbögen](https://github.com/edigonzales/interlis-compiler/blob/main/docs/contracts/norm-decisions.md#xtf-decision-39)
`c1, c2` vor `a1, a2`. Bei 36 [gruppierten Strukturattributen](https://github.com/edigonzales/interlis-compiler/blob/main/docs/contracts/norm-decisions.md#xtf-decision-41)
erhält jeder Eintrag ein eigenes Attribut-Element. Betroffen sind 30
Linienelement-, vier Objektname- und zwei Flächenelement-Attribute.

`Geometriearten.xtf` ist ein Ausschnitt mit je einer Quelle, einem Rinnsal,
einem Unterstand, einem Messpunkt und den beiden zugehörigen Nachführungen.
[EinzelobjekteTest](../integration-tests/src/test/java/guru/interlis/dmav/EinzelobjekteTest.java)
weist jeder der 37 geprüften Arten alle drei Geometrien zu und vergleicht
die tatsächlich beanstandeten TIDs und Regelkennungen. Elf Arten verlangen
Linien, fünf Punkte und sechs Flächen. Bei fünfzehn Arten sind Punkte verboten.

Die [Messanleitung](../benchmarks/README.md) vergleicht
den Grundbestand mit und ohne Zusatzmodell.
