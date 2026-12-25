# Rohrleitungen

Die [Originalquelle](../models/upstream/dmav/DMAV_Rohrleitungen_Validierung_V1_1.ili)
projiziert Leitungsobjekte und vergleicht eine Höhe über den mehrwertigen
Pfad `Punktelement->Hoehengeometrie` mit 0.0. Der strenge Compiler weist
diesen Pfad zurück. Der [Regressionstest](../integration-tests/src/test/java/guru/interlis/dmav/PipelineTest.java)
prüft den Fehler am Höhenattribut.

Die [lokale Variante](../models/local/DMAV_Rohrleitungen_Validierung_Inspection_V1_1.ili)
verwendet `INSPECTION OF`. CH092551 prüft jedes Punktelement einzeln.
Der Alias `Punktelement` bezeichnet jetzt eine Struktur. Der Ausdruck,
die Regelkennung und die Übersetzungen bleiben erhalten. Ein leeres BAG
ergibt keine Zeile. CH101503 prüft weiterhin den Messpunkt per Projektion.

Eine Höhe von 0.000 verletzt die jeweilige Regel. Fehlt die optionale
Höhe, bleibt der Vergleich undefiniert. Die weiteren Punkte werden geprüft.
Für CH092551 gehören BID und TID zum Leitungsobjekt. `/Punktelement[2]`
bezeichnet das zweite Vorkommen im Transfer, auch bei identischen Werten.
Die Nummer ist keine dauerhafte Identität und kein Index im INTERLIS-Modell.

## FULL-Fälle

Der [Grundbestand](../testsuite/datasets/Rohrleitungen.xtf) enthält den
Rohrleitungsbasket des [Gesamttransfers](https://github.com/geostandards-ch/DMAV-Testsuite/tree/be68483050bc61fa1ef79dfcbb2213ea2d05c16e).
Der Auszug beschränkt den Modellheader auf Rohrleitungen und erhält BID,
TIDs und Werte. Er enthält eine Nachführung, zwei Leitungsobjekte, ein
Signal und einen Messpunkt. Beide geprüften Höhen fehlen. Jede Zusatzregel
hat genau eine Auswertung mit `UNDEFINED_BY_DATA`. Der Einzellauf endet
mit Code 0. Es sind keine Referenzdaten erforderlich.

Im entpackten Paket lassen sich die [Testpaare](../testsuite/cases/Rohrleitungen)
auch getrennt ausführen. Jedes Paar enthält nur die Nachführung,
einen Messpunkt und ein Leitungsobjekt. Bei CH092551 hat dieses zwei
Punktelemente, bei CH101503 eines.

```sh
bin/dmav validate --profile rl --scope 449 testsuite/datasets/Rohrleitungen.xtf
bin/dmav test Rohrleitungen
bin/dmav test CH092551
bin/dmav test CH101503
bin/dmav validate --profile rl --scope 449 testsuite/cases/Rohrleitungen/CH092551/invalid.xtf
```

Der letzte Aufruf liefert Code 1 für das zweite Punktelement. Beim
Messpunkt enthalten beide Fälle auch Genauigkeit und Zuverlässigkeit.
So bleibt die Verletzung auf die getestete Höhenregel beschränkt.
Die [Messungen](../benchmarks/README.md) vergleichen die Zusatzprüfung
bei einem und bei vielen Leitungsobjekten.
