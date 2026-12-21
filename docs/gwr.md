# GWR offline prüfen

`strict-gwr` ergänzt die bestehenden Modelle durch zwei kleine Projection-Views.
[GWRC02a](../models/local/gwr/DMAV_BodenbedeckungGwr_Validierung_V1_1.ili)
prüft die Bodenbedeckung und
[GWRC02c](../models/local/gwr/DMAV_EinzelobjekteGwr_Validierung_V1_1.ili)
die Einzelobjekte. Die Bedingung und die mehrsprachigen Meldungen stammen
aus dem [Geowerkstatt-Stand 53fdc0e](https://github.com/geowerkstatt/DMAV_ilivalidator/tree/53fdc0e93c253520888475b85abc4d4dae8d72fa/repositories/dmav_V1_1/validation_models).
Nur definierte EGID-Werte lösen eine GWR-Abfrage aus.

## Eigene Datenbank

```sh
bin/dmav validate --profile strict-gwr --scope 449 --gwr data.sqlite meine-daten.xtf
```

Pro Lauf gilt genau eine Gemeinde. Die BFS-Nummer im Bereich 0 bis 9999
bindet der Starter als numerischen Parameter
`DMAV_GwrRuntime_V1_0.Municipality` vom Typ `IliValidGwr_V1_0.MunicipalityId`.
Der allgemeine Parameter `IliVRuntime_V1_0.Scope` bleibt Text. Der Starter
verlangt eine vorhandene Datei und die Gemeinde. Das SDK weist bei fehlender
Parameterbindung die betroffenen Auswertungen als `MISSING_RUNTIME_CONTEXT` aus.

Die SQLite-Datei muss für die gewählte Gemeinde eine vollständige Tabelle
`building` mit den Spalten `EGID` und `GGDENR` enthalten. Eine unbekannte
Gemeinde ergibt eine leere Treffermenge. Aus einem Teilbestand lässt sich
deshalb kein verlässliches fachliches Urteil ableiten. Die Software prüft
weder die Aktualität noch die fachliche Vollständigkeit eines gelieferten Registers.

Der Java-Provider `guru.interlis.gwr.GwrFunctions` implementiert ausschliesslich
`IliValidGwr_V1_0.egidExistsInGWR`. Das SDK kann eine eigene lesende
`GwrSource` übergeben. Der SQLite-Adapter öffnet beim ersten benötigten Zugriff
eine Verbindung im Lesemodus. Er prüft Tabelle und Spalten beim Vorbereiten der
parametrisierten Abfrage und liest nur die EGIDs der Gemeinde. Die Verbindung
wird unmittelbar danach geschlossen. Eine fehlende oder unlesbare Tabelle ist
ein Betriebsfehler. Für grosse Datenbanken ist ein vorhandener Index auf
`building(GGDENR)` sinnvoll.

`FunctionContext.prepareArgument` teilt die unveränderliche EGID-Menge für
denselben gebundenen Parameter zwischen beiden Views einer Sitzung.
Die nachfolgenden Objekte benötigen nur einen Mengenvergleich. Neue Sitzungen
lesen den gewählten Datenbestand erneut. Die Datenbank wird weder verändert
noch angelegt. Es gibt keinen Download und keinen impliziten Ersatzbestand.

## Reproduzierbare Gegenproben

Die [Testdatenbank](../testsuite/references/gwr/buildings.sqlite) ist synthetisch.
Sie lässt sich in einer leeren SQLite-Datei mit folgendem SQL nachvollziehen.

```sql
CREATE TABLE building (EGID INTEGER PRIMARY KEY, GGDENR INTEGER NOT NULL);
INSERT INTO building VALUES (102,449),(103,449),(104,449),(105,449),(999,450);
CREATE INDEX municipality ON building(GGDENR);
```

Bei Gemeinde 449 bestehen die IDs 102 und 105. Die ID 999 existiert nur
in Gemeinde 450 und löst bei 449 genau die erwartete Meldung aus.

```sh
bin/dmav validate --profile strict-gwr --scope 449 \
  --gwr testsuite/references/gwr/buildings.sqlite \
  --refdata testsuite/references/synthetic/Liegenschaft.xtf \
  testsuite/cases/Bodenbedeckung/GWRC02a/valid.xtf \
  testsuite/cases/Einzelobjekte/GWRC02c/invalid.xtf
```

Erwartet wird GWRC02c und Code 1. Die Einzelobjekte im grossen Grundbestand
besitzen keine EGID. Für den technischen Gesamttest erzeugt JUnit eine eigene
temporäre Tabelle aus den 863 EGID-Werten der Bodenbedeckung. Dieser Test prüft
das Zusammenspiel aller Modelle. Der fachliche Nachweis für beide Regeln
beruht auf den getrennten Positiv- und Negativfällen.
