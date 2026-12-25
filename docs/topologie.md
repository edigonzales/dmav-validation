# Semantik der Topologiefunktionen

`pointInPoints` bindet die beiden direkten Koordinatenattribute bei der
Planung. Der Provider indexiert die XY-Werte der Referenzobjekte numerisch
in einer Hashmenge. Identische konstante Auswahlen mit demselben
Referenzattribut teilen den Index pro Sitzung, auch über verschiedene
Validierungsmodelle hinweg. Ein Treffer steht auch bei weiteren unbestimmten
Referenzkoordinaten fest. Bei unvollständigem Index bleibt ein fehlender
Treffer offen. Die Messpunktregeln verwenden einzelne Koordinaten.
Bei [Grundstücken](grundstuecke.md) prüft der Provider Start- und
Endpunkte der Linien und Flächenringe, einschliesslich Innenringen.
Kreisbogenhilfspunkte bleiben ausgenommen. Für `UNDEFINED` als letztes Argument
liest der Provider das Feld `ProjectedCoord2.Value` aus der lokalen
Elements-Variante. Der optionale SDK-Beobachter von `DmavTopologyFunctions`
erhält einmal pro aufgebautem Index die Anzahl verschiedener XY-Positionen.

`GeometryEngine.prepareLines` bereitet vollständige zweidimensionale
Referenzlinien und einzelne Aussen- und Innenringe vor. Das optionale
`LineIndex`-Ergebnis gilt innerhalb einer Sitzung. Die JTS-Engine prüft
zuerst die exakte, richtungsunabhängige Segmentzugehörigkeit. Für
`coversWithTolerance` bildet sie die Schnittmenge der zutreffenden
Referenzen. Erst wenn kein exakter gemeinsamer Treffer besteht, wird
ein räumlicher Endpunktindex aufgebaut. Der zweite Durchgang umfasst
auch Segmente mit exakten Treffern. Nur so bleibt eine andere gemeinsame
Referenz innerhalb der Toleranz auffindbar. Bei `covers` genügt die
exakte Zugehörigkeit jedes Segments zu irgendeiner Referenz.
[Vergleichsregeln und Grenzwerte](https://github.com/edigonzales/interlis-compiler/blob/main/docs/contracts/norm-decisions.md#punkt--und-grenzvergleiche-in-dmav)
gelten für beide Topologieversionen. Fehlende oder numerisch unentscheidbare
Geometrieauswertungen ergeben keine fachliche Verletzung.

`isGeometrySpatiallyEqual` ist an die lokale Topologieversion
`2026-02-26-interlis-java.1` gebunden. `GeometryEngine.prepareSurfaceUnion`
bereitet vollständige zweidimensionale Flächen vor. Für dieselbe konstante
Auswahl und dasselbe Attribut teilen die Regeln eine Vorbereitung je Sitzung.
Die JTS-Engine validiert die Originalringe, prüft die Ausdehnungen und
vereinigt die Flächen räumlich gruppiert. Sie vergleicht die beidseitige
Überdeckung mit der vorgegebenen Distanz in Modellkoordinaten.
Innenringe und getrennte Komponenten bleiben erhalten. Der erste maximale
Sehnenfehler beträgt ein Zwanzigstel der Toleranz. Bei Unsicherheit prüft die
Engine Originalstützpunkte gegen die ursprünglichen Segmente und verfeinert
die Approximation bis zu zweimal um Faktor acht. Numerisch unentscheidbare
Ergebnisse bleiben als `UNSUPPORTED_VALUE` offen. Bei einer belegten Abweichung
kann die Funktion über `evidence` einen räumlichen Nachweis mitgeben.

`isInside` bindet die beiden Attributkonstanten und die Punktgenauigkeit
bei der Planung. Es prüft genau einen Punkt gegen eine oder mehrere Flächen.
Eine leere Auswahl liefert `FALSE`. Ein Punkt im Inneren oder auf dem Rand
zählt als Treffer. Für einen Punkt ausserhalb, auch in einem Loch, genügt
ein quadrierter Abstand zum nächsten Rand von höchstens `q²/2`. Dabei ist
`q` die Schrittweite der ersten Achse des Punktattributs. Die JTS-Engine
grenzt Kandidaten mit einem STRtree ein und prüft die Originalsegmente
einschliesslich der Kreisbögen. Sie verwendet exakte Dezimalvergleiche
an Geraden und Intervallrechnung an Bögen. Unentscheidbare Ergebnisse
bleiben offen. An sehr nahen Grenzen kann das Ergebnis von einer
polygonalen Pufferapproximation abweichen.

`geometricFilter` liefert alle passenden Objekte in der Reihenfolge
der Kandidaten als BAG. Die Punktprüfung umfasst den Rand mit Toleranz
null. Der gebundene Koordinatenpfad und der Flächenpfad bestimmen die
Geometrien. Bei einer direkt übergebenen Klassenpopulation liest der
Validator die Kandidaten mit einem Cursor. Pro Sitzung und konstanter
Auswahl wird der räumliche Index einmal aufgebaut. Der letzte Punkt
kann für mehrere abgeleitete Schlüsselbestandteile wiederverwendet werden.
Die [Gebäudeadressen](gebaeudeadressen.md) verlangen anschliessend eine
eindeutige Referenz. Der räumliche Filter selbst kennt keinen Modellnamen.
