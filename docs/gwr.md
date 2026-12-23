# GWR offline prüfen

`strict-gwr` ergänzt die bestehenden Modelle durch drei Projection-Views.
[GWRC02a](../models/local/gwr/DMAV_BodenbedeckungGwr_Validierung_V1_1.ili)
prüft die Bodenbedeckung und
[GWRC02c](../models/local/gwr/DMAV_EinzelobjekteGwr_Validierung_V1_1.ili)
die Einzelobjekte. Die Bedingung und die mehrsprachigen Meldungen stammen
aus dem [Geowerkstatt-Stand 53fdc0e](https://github.com/geowerkstatt/DMAV_ilivalidator/tree/53fdc0e93c253520888475b85abc4d4dae8d72fa/repositories/dmav_V1_1/validation_models).
Die [Adressvariante](../models/local/gwr/DMAV_GebaeudeadressenGwr_Validierung_V1_1.ili)
ergänzt die zwölf lokalen Prüfungen um zehn weitere. Damit umfasst das Profil
106 Regeln. GWRC10 bleibt inaktiv, die Gemeindeverzeichnisprüfung CH112352
gehört nicht zum Profil.

## Gebäudeadressen

```sh
bin/dmav validate --profile strict-gwr --scope 449 \
  --gwr testsuite/references/gwr/addresses.sqlite \
  --refmapping testsuite/mappings/Gebaeudeadressen.xtf \
  testsuite/datasets/Gebaeudeadressen.xtf
bin/dmav test GWRC08
```

Die Gemeinde muss für den Mengenvergleich vollständig geliefert werden.
Der Ortsname und die PLZ stammen aus der räumlich bestimmten ZIP-Referenz.
Die [lokalen Signaturen](../models/local/gwr/IliValidGwrExtensions_V1_0.ili)
akzeptieren die ungeordneten Namen als BAG. Die drei ursprünglichen LIST-
Signaturen bleiben im Originalmodell erhalten.

| Prüfung | Entscheidung in der lokalen Variante |
|---|---|
| GWRB01 | Bei gesetzter EDID müssen alle Sprachvarianten der Lokalisation in der Gemeinde vorkommen. |
| GWRB02 | Der Strassenname des Eingangs muss exakt einer AV-Variante entsprechen. Status 1007 und 1008 sind ausgenommen. |
| GWRC02, GWRC03 | Die EGID bzw. das vollständige Paar EGID/EDID muss zur Gemeinde gehören. Ohne vollständiges Paar entfällt GWRC03. |
| GWRC04 | Ein SET-Vergleich verlangt alle Gemeinde-EGIDs mit Status 1004 oder 1005 in den Gebäudeadressen. Andere AV-Module ersetzen fehlende Eingänge nicht. |
| GWRC05, GWRC07 | Projektierte und vergangene Gebäude dürfen im GWR weder 1004 noch 1005 haben. Reale Gebäude dürfen nicht 1001, 1002, 1003 oder 1008 haben. |
| GWRC08 | Bei realen Eingängen mit gleicher Adresse und Registerstatus 1004 oder 1005 genügt ein passendes Paar, auch bei mehreren Kandidaten. Ohne Adresstreffer liegt kein Widerspruch vor. |
| GWRC09 | Bei gleichem Paar muss die reale Adresse stimmen. Ausgenommen sind Status 1007 und 1008. Bei inoffiziellen Eingängen darf die Hausnummer in der AV fehlen. |
| GWRC13 | Für reale Eingänge der Bodenbedeckung mit Status 1004 oder 1005 und Kategorie ausserhalb 1010 und 1080 gilt die Untergrenze laut Meldung. Nur weniger AV-Eingänge lösen die Warnung aus. Der Geowerkstatt-Ausdruck verlangt Gleichheit. |

GWRC08 und GWRC09 vergleichen Strasse und Hausnummer ohne Beachtung der
Grossschreibung. PLZ und Ortsname müssen exakt stimmen. Bei mehreren
Sprachen genügt ein Treffer. Die zehn FULL-Paare nutzen das synthetische
`address-cases.sqlite`. Der grosse Testbestand `addresses.sqlite` bildet
die 925 Eingänge und 919 EGIDs aus dem AV-Basket mit künstlichen
Registermerkmalen nach. Beide SQL-Exporte liegen neben den SQLite-Dateien.
Sie prüfen die Ausführung und ersetzen keinen Abgleich mit dem echten GWR.

## Eigene Datenbank

```sh
bin/dmav validate --profile strict-gwr --scope 449 --gwr data.sqlite meine-daten.xtf
```

Pro Lauf gilt genau eine Gemeinde. Die BFS-Nummer im Bereich 0 bis 9999
bindet der Starter als numerischen Parameter
`DMAV_GwrRuntime_V1_0.Municipality` vom Typ `IliValidGwr_V1_0.MunicipalityId`.
Der allgemeine Parameter `IliVRuntime_V1_0.Scope` bleibt Text. Der Starter
erwartet eine GWR-Quelle und die Gemeinde. Das SDK weist bei fehlender
Parameterbindung die betroffenen Auswertungen als `MISSING_RUNTIME_CONTEXT` aus.

Die SQLite-Datei muss für die gewählte Gemeinde eine vollständige Tabelle
`building` mit den Spalten `EGID` und `GGDENR` enthalten. Eine unbekannte
Gemeinde ergibt eine leere Treffermenge. Aus einem Teilbestand lässt sich
deshalb kein verlässliches fachliches Urteil ableiten. Die Software prüft
weder die Aktualität noch die fachliche Vollständigkeit eines gelieferten Registers.

Für reine EGID-Prüfungen teilt `FunctionContext.prepareArgument` die lokale
EGID-Menge zwischen beiden Views. Dafür reichen die zwei Spalten aus.
Bei Adressprüfungen benötigt der Adapter zusätzlich `building.GSTAT` und
`entrance(EGID, EDID, STRNAME, DEINR, DPLZ4, DPLZNAME)`. Ältere Auszüge
ohne `GKAT` oder `DOFFADR` erhalten keine Kategorieausnahme bzw. gelten
als offiziell. Für diese Ausnahmen einen vollständigen Auszug verwenden.

Der Provider verwendet über `FunctionContext.sessionValue` eine lesende
Transaktion je Sitzung. Ein LEFT JOIN liest die Gemeinde einschliesslich
der Gebäude ohne Eingänge. Die Funktionen teilen Indizes für EGID, Paare,
Anzahl Eingänge und Strassennamen. Unbekannte EGIDs werden höchstens einmal
pro Kennung über die Gemeinde hinaus gesucht. Bei GWRC08 genügt ein
passendes lokales Paar. Andernfalls werden alle Kandidaten derselben PLZ
gemeindeübergreifend einmal pro PLZ geladen. Für grosse Register empfehlen
sich Indizes auf `building(GGDENR)`, `building(EGID)`, `entrance(EGID, EDID)`
und `entrance(DPLZ4)`. Die Sitzung schliesst die Verbindung auch bei Abbruch.
Das SDK akzeptiert über `GwrSource.open` eigene lesende Datenquellen.

## Zwölf-Stunden-Cache

```sh
bin/dmav validate --profile strict-gwr --scope 449 --gwr auto meine-daten.xtf
```

Mit `auto` wählt der Starter die Quelle wie
[Eisenhuts GwrDownload](https://github.com/claeis/ilivalid-gwr/blob/dfea3a3d036013b8aca1a2bfc89dea607c333a3a/src/main/java/org/interlis2/ilivalid_gwr/impl/GwrDownload.java).
Pro Einstellung hat die Java-Systemproperty Vorrang vor der Umgebungsvariable.

1. `ILIVALID_GWR_DUMP_HARDFILE` bezeichnet eine feste lokale SQLite-Datei ohne Cache.
2. `ILIVALID_GWR_DUMP` bezeichnet eine Datei oder eine HTTP(S)-URL.
3. Ohne diese Einstellungen lädt der Starter `https://public.madd.bfs.admin.ch/ch.zip`.

Eine direkte Angabe mit `--gwr DATEI` oder `--gwr URL` übersteuert diese Auswahl.
Lokale SQLite-Dateien werden direkt verwendet. Lokale ZIPs werden beim ersten
Zugriff und bei neuerem Änderungsdatum entpackt. Im Archiv muss `data.sqlite`
auf oberster Ebene liegen. Nur vertrauenswürdige Quellen verwenden.

Vor dem Start des Validators prüft der Starter einmal die lokale Kopie unter
`~/.dmav/gwr/<Quellhash>/data.sqlite`. Für entfernte Quellen gilt die Zeit
seit dem letzten erfolgreichen Abruf. Bis einschliesslich 43 200 000 ms
erfolgt kein Netzaufruf. Danach wird die Quelle erneut geladen. Parallele
Prozesse teilen sich eine Sperre pro Quelle. Die neue Datei ersetzt die alte
atomar nach Prüfung des SQLite-Dateikopfs und bei ZIP zusätzlich der Prüfsumme.
Die Schema-Prüfung erfolgt anschliessend im Plugin. Bei einem Download- oder
Entpackfehler bleibt die alte Kopie erhalten, der Aufruf endet mit Code 2.
Der nächste Aufruf versucht die Aktualisierung erneut.
Das Alter im Cache sagt nichts über den fachlichen Datenstand aus.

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
