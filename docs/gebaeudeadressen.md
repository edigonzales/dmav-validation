# Gebäudeadressen

Im entpackten Paket prüft der erste Aufruf den kommunalen Grundbestand,
der zweite zwölf Regelpaare ohne und zehn mit GWR.

```sh
bin/dmav validate --profiles testsuite/examples/local/profiles.tsv --profile ga --scope 449 \
  testsuite/datasets/Gebaeudeadressen.xtf
bin/dmav test Gebaeudeadressen
```

Der [Mapping-Eintrag](../testsuite/mappings/Gebaeudeadressen-449.xtf) wählt
die Bodenbedeckung und einen lokalen Auszug des Ortschaftenverzeichnisses.
Beide liefern nur Referenzen. Das [Profil ga-bb](cli.md) prüft zusätzlich die gelieferte Bodenbedeckung in einer eigenen Sitzung.
Das [Mapping ohne Scope](../testsuite/mappings/Gebaeudeadressen.xtf) dient
den technischen CLI-Tests. Die [Regelpaare](../testsuite/cases.tsv) verwenden
ein einzelnes [Gebäude](../testsuite/references/synthetic/Gebaeude.xtf) und
ein [synthetisches PLZ-Quadrat](../testsuite/references/synthetic/PLZ.xtf).
Mit `ga-gwr` kommt eine [zweite View mit zehn Registerprüfungen](gwr.md) hinzu.

## Modellwahl

Das [Original](../models/upstream/dmav/DMAV_Gebaeudeadressen_Validierung_V1_1.ili)
bleibt als Compiler-Gegenprobe erhalten. In den ausführbaren Profilen
verwendet [dmav.ini](../config/dmav.ini) die
[lokale Variante](../models/local/DMAV_Gebaeudeadressen_Validierung_Strict_V1_1.ili)
mit denselben zwölf Regelkennungen.

* `geometricFilter` liefert ein BAG. Die zusätzliche
  [Funktionsdeklaration](../models/local/DMAV_Gebaeudeadressen_Funktionen_V1_0.ili)
  typisiert `uniqueZip` als externe Referenz. Der Java-Dienst verlangt
  genau einen Treffer und bewahrt die Identität der Quelldatei.
  Bei keinem Treffer bleibt GWRB05 mit `MISSING_RUNTIME_CONTEXT` offen,
  bei mehreren mit `UNSUPPORTED_VALUE`. Grenzpunkte gehören zu allen
  berührten Flächen. Eine zufällige Wahl nach Dateireihenfolge entfällt.
* GWRA17 prüft `THIS` pro Eingang. Die frühere WHERE-Bedingung steht
  als Voraussetzung einer Implikation in einem MANDATORY CONSTRAINT.
  Im Grundbestand sind 860 reale Eingänge der Bodenbedeckung betroffen.
* Die Variante lässt die inaktiven GWR-Regeln samt ihren noch aktiven
  Metadaten weg. Der Test des Originals erwartet 55 Metadatenkonflikte,
  einen Typfehler bei der Zuweisung und den unzulässigen SET-Kontext.

| Regeln | Was geprüft wird |
|---|---|
| CH193851, CH194051 | Status der Lokalisation und provisorische Attribute |
| CH194254, GWRA17 | Lage im Gebäude und Übereinstimmung mit dem Gebäude derselben EGID |
| CH194451, GWRB03, GWRB04 | Hausnummer und Lokalisation |
| CH194651, GWRA09a | Eindeutigkeit von EGID und EDID insgesamt und für reale Eingänge |
| CH194751, GWRA14 | Gemeinsames Vorliegen von EGID und EDID |
| GWRB05 | Eindeutigkeit der realen Adresse aus PLZ, Ortschaftsname, Lokalisationsnummer und Hausnummer |

CH193851, CH194451, GWRB04 und GWRB05 melden Warnungen.
Der Fehlerfall GWRA09a verletzt zugleich CH194651.

## Herkunft und Ergebnisse

Der [FULL-Basket](../testsuite/datasets/Gebaeudeadressen.xtf) stammt aus
der [DMAV-Testsuite](https://github.com/geostandards-ch/DMAV-Testsuite/tree/be68483050bc61fa1ef79dfcbb2213ea2d05c16e).
Fünf Kreisbögen und zwei gruppierte Textpositionen wurden in die strikte
XTF-2.4-Darstellung überführt. Der Header nennt das Primärmodell.
20 Nachführungen, 85 Lokalisationen und 925 Eingänge ergeben 1 030
Primärobjekte. Davon sind 916 Eingänge real und neun projektiert.
Mit beiden Referenzen werden alle zwölf Regeln je 925-mal ausgewertet,
einschliesslich erfüllter Implikationen und herausgefilterter Zeilen.
Ohne Referenzen bleiben CH194254 (869), GWRA17 (860) und GWRB05 (916)
offen. Der Lauf endet dann ohne Fachfehler mit Code 5.

Der [Referenzauszug](../testsuite/references/swisstopo/OfficialIndexOfLocalities_449.xtf)
enthält die drei PLZ-Gebiete 2535 Frinvillier, 2536 Plagne und 2537 Vauffelin
sowie die zugehörigen drei Locality-Objekte. Quelle ist das Bundesamt für
Landestopografie swisstopo, Amtliches Ortschaftenverzeichnis mit Postleitzahl
und Perimeter, LV95, `OfficialIndexOfLocalities_V1_0.xtf`.
SHA-256 der lokalen Gesamtdatei
`7334506ebc377738192d4c210c5dc20992e91be3007b3da4fbfb2994a9114e3a`.
Der Originalheader bleibt erhalten. Bei Auswahl über das Mapping erfordert
der zusätzliche Headername `GeometryCHLV03_V2` kein `--ref-model`.
Ein tatsächlich gelieferter unbekannter Basket bleibt ein Fehler.

## Laufzeit

Der [räumliche Filter](topologie.md) fragt pro Eingang den sitzungslokalen
Index der Flächenhüllen ab und prüft nur Kandidaten geometrisch exakt.
Bis zu 32 vorbereitete Flächen bleiben zur Wiederverwendung im Speicher.
Die Filterbedingung `EGID=={EGID}` bindet den Wert am aktuellen Eingang.
Ein Hashindex auf der statisch gefilterten Bodenbedeckung liefert dazu
die Gebäude. Es gibt keine Modellsuche und keine neue Ausdruckskompilation
pro Eingang. [Messung und Aufruf](../benchmarks/README.md#gebäudeadressen).
