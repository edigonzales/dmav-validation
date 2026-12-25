# Einmalige Einrichtung

1. In [profiles.tsv](profiles.tsv) pro Prüfprofil eine Zeile mit drei durch Tabulatoren getrennten Feldern eintragen. Der Kurzname dient der CLI, der Titel dem Dropdown und die letzte Spalte verweist auf eine INI. Zulässig sind Pfade relativ zur Liste, absolute Pfade, HTTPS-Adressen und `ilidata:`-Kennungen.
2. In [installation.properties](installation.properties) das kantonale `data-repository` und die einmalig publizierte `refmapping`-Quelle eintragen. Lokale Pfade beziehen sich auf das Verzeichnis dieser Datei. `gwr` kann eine lokale SQLite-Datei, ein ZIP oder eine URL bezeichnen. Ohne Eintrag gilt `auto`. In Properties-Dateien unter Windows Schrägstriche verwenden.
3. Mit `bin/dmav profiles` und `bin/dmav validate --profile lfp3 --explain-config` die Einrichtung prüfen. Für einen ersten Netzabruf `--online-refdata` verwenden. Es sind keine kantonalen Produktivkennungen vorbelegt.

Für eine lokale **Testinstallation** genügt in `installation.properties` die Zeile
`refmapping=../testsuite/examples/local/mapping.xtf`. Das Beispiel enthält
Einträge für Fixpunkte, Bodenbedeckung und Gebäudeadressen in Gemeinde 449.
Die [Beispielliste](../testsuite/examples/local/profiles.tsv) bindet dieselben
Daten direkt ein und funktioniert ohne Installationseintrag. Beide Wege
sind Alternativen. Mehrere Mapping-Quellen werden vereinigt.

## Ein Profil anlegen

[lfp3.ini](profiles/lfp3.ini) erbt die gemeinsamen Einstellungen. Die
[Variante für zwei Modelle](profiles/ga-bb.ini) nennt beide Modelle und beide
Pflicht-Topics. `models` bestimmt die Primärmodelle. `mandatoryBaskets`
verlangt die angegebenen Topics, `bannedBaskets=ANY` verbietet die übrigen.
`optionalBaskets` lässt weitere Topics eines gewählten Modells zu.
`skippedBaskets` nimmt Primärbaskets aus der fachlichen Verarbeitung.
Listen verwenden Semikola. `separateModels=true` trennt die Sitzungen auch
beim direkten Validatoraufruf. Der Starter verlangt diese Trennung immer.

GWR-Profile erben [dmav-gwr.ini](dmav-gwr.ini) und binden über `scopeParameter`
die numerische Gemeinde. Das jeweilige `additionalModels` aktiviert die
Prüfungen. Ein registriertes Plugin allein aktiviert keine Regel.

## Referenzen publizieren

Ein [Mapping](../testsuite/examples/local/mapping.xtf) verbindet den textuellen
Scope und das Topic mit einer oder mehreren publizierten Referenzen.
`RefData.refdata` akzeptiert `ilidata:`, `file:` und direkte HTTPS-Adressen.
`DatasetIdx16.File.path` im Katalog bleibt relativ zum Repository.
Eine gecachte INI oder Mapping-Datei behält ihren HTTPS-Ursprung. Ein
`file:../daten/a.xtf` darin ist relativ zur ursprünglichen URL.
Für alle Modelle eines Kombiprofils muss ein konfiguriertes Mapping passen.
Lieferdaten ersetzen fehlende Referenzen nie.

Der Validator hält HTTPS-Kopien zwölf Stunden unter `~/.interlis/reference-data`.
Es gibt einen separaten [GWR-Cache](../docs/gwr.md). Ohne Freigabe erfolgen
keine Netzabrufe. Die Testdaten sind ausschliesslich lokale Beispiele.

## Gemeinsame Konfiguration

Die Verteilung enthält [dmav.ini](dmav.ini) für die 95 Regeln des Profils
`strict` und [dmav-gwr.ini](dmav-gwr.ini) für `strict-gwr`. Die zweite Datei
erbt die erste und ergänzt die GWR-Views für Bodenbedeckung, Einzelobjekte und Gebäudeadressen. Die
[lokalen Kennungen](ilidata.xml) bezeichnen jeweils eine INI-Datei.
Die Standardkonfiguration enthält weder Testdaten noch eine Gemeinde.

Die Kataloge in `config` und [testsuite](../testsuite/ilidata.xml) sind
XTF-2.3-Transfers für `DatasetIdx16` vom 21. November 2018. Der Validator
wählt das mitgelieferte Modell anhand des Headers und verwendet denselben
Transferplan für beide Kataloge. Auch die Ausgabe vom 10. Oktober 2022 wird
unterstützt. Die Version im XTF-Header bezeichnet das Katalogmodell.
Das Feld `version` im einzelnen Eintrag bezeichnet den jeweiligen Datensatz.

## Wozu dienen die Abschnitte pro Modell?

Eckige Klammern kennzeichnen in der INI einen Abschnitt. Eine einzelne
Fachprüfung lässt sich als allgemeines Zusatzmodell konfigurieren.

```ini
["PARAMETER"]
additionalModels="DMAV_FixpunkteKategorie3_Validierung_V1_1"
```

Bei jeder Lieferung wird dieses Prüfmodell aktiviert. Dieselbe Angabe unter
`[interlis.validator.model.DMAV_FixpunkteAVKategorie3_V1_1]` aktiviert es
nur, wenn das betreffende Primärmodell ausgewählt ist. So kann ein gemeinsames
Profil auch einzelne Lieferungen prüfen. Die View im Prüfmodell bestimmt
die Objektmenge. Die Bedingung in der INI bestimmt die Modellauswahl vor
der Kompilation. Die Zuordnung von Referenzdaten hängt von den später
gelesenen Baskets ab.
