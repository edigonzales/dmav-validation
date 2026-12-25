# Modellstände und Profile

`./gradlew modelProfiles` prüft alle 51 Originaldateien im [SHA-256-Verzeichnis](SHA256SUMS)
und erstellt vier getrennte flache Modellverzeichnisse unter `build/profiles`.
Im ZIP liegen diese unter `models`. Für die manuelle Prüfung im Projekt-
oder Paketverzeichnis genügt `shasum -a 256 -c models/SHA256SUMS`.
Die 13 lokalen Quellen liegen separat unter [local](local).
Ein rekursiver Modellsuchpfad über alle Profile wäre mehrdeutig.

| Profil | Auswahl und Zweck |
|---|---|
| original | Neun veröffentlichte Validierungsmodelle, unveränderte Topologie. Dient dem Vergleich und den negativen Compilertests. |
| strict | Zehn Zusatzmodelle einschliesslich der Gemeindeprüfung, 95 Regeln. |
| geowerkstatt | Neun Validierungsmodelle, eigene Topologie und Gemeinden95 von Geowerkstatt. Dient dem Quellenvergleich. |
| strict-gwr | strict plus typisierter Gemeindeparameter und drei zusätzliche Views, 107 Regeln. |

Das CLI-Kommando `dmav validate` akzeptiert die beiden ausführbaren Profile.
Die 94 bzw. 107 deklarierten Zusatzregeln in den beiden Quellprofilen sind
keine Aussage über deren Kompilierbarkeit oder verfügbare Referenzdaten.

Die [INI-Konfiguration](../config/README.md) bestimmt, welche Modelle
aus dem Profil für eine konkrete Lieferung aktiviert werden.

## Aktivierbare Zusatzmodelle

- `DMAV_FixpunkteKategorie3_Validierung_V1_1`
- `DMAV_Einzelobjekte_Validierung_ElementCount_V1_1`
- `DMAV_Toleranzstufen_Validierung_V1_1`
- `DMAV_Nomenklatur_Validierung_V1_1`
- `DMAV_Bodenbedeckung_Validierung_V1_1`
- `DMAV_HoheitsgrenzenAV_Validierung_V1_0`
- `DMAV_HoheitsgrenzenAV_Gemeinde_Validierung_V1_0` mit [BFS_Municipalities_V1](../docs/gemeinden.md)
- `DMAV_Grundstuecke_Validierung_V1_1`
- `DMAV_Gebaeudeadressen_Validierung_Strict_V1_1`
- `DMAV_Rohrleitungen_Validierung_Inspection_V1_1`
- `DMAV_BodenbedeckungGwr_Validierung_V1_1` und `DMAV_EinzelobjekteGwr_Validierung_V1_1` nur für strict-gwr

[Einzelobjekte](../docs/einzelobjekte.md) verwendet seit der lokalen Version
`2026-12-20-elementCount` für Struktur-BAGs an 81 Stellen `elementCount`.
Die [Topologievariante](../docs/perimeter.md) behält den importierten Namen und
die bestehende Version `2026-02-26-interlis-java.1`. Für den Flächenvergleich
sind die beiden Mengenparameter passend zu den tatsächlichen Argumenten
deklariert. Die drei ursprünglichen [GWR-Quellen](local/gwr) tragen die Version `2026-12-21`.
Für `strict-gwr` kommen `DMAV_GebaeudeadressenGwr_Validierung_V1_1` und
`IliValidGwrExtensions_V1_0` vom 23. Dezember 2026 hinzu. Drei Funktionen
akzeptieren BAG für die mehrsprachigen Namen. `category` liefert die
Gebäudekategorie für GWRC13. Die Originalsignaturen bleiben unverändert.
Die [Elements-Variante](local/Elements_V1_0.ili) mit Version
`20251015-projection.1` liefert projizierte Koordinaten als
`BAG OF ProjectedCoord2`. Nur `strict` und `strict-gwr` verwenden diese
Deklaration. Das [Grundstücke-Validierungsmodell](../docs/grundstuecke.md),
der strenge Compiler und die Originaldeklarationen bleiben unverändert.

Die [Gebäudeadressen](../docs/gebaeudeadressen.md) binden die
[typisierte Funktion](local/DMAV_Gebaeudeadressen_Funktionen_V1_0.ili)
an eine generische Implementierung für eindeutige Referenzen. Die
[Variante](local/DMAV_Gebaeudeadressen_Validierung_Strict_V1_1.ili)
prüft GWRA17 pro Eingang und erhält die zwölf aktiven Regelkennungen.

Für [Rohrleitungen](../docs/rohrleitungen.md) verwenden beide strikten Profile die
[lokale Variante](local/DMAV_Rohrleitungen_Validierung_Inspection_V1_1.ili)
`2026-12-22-inspection.1`. Die erste View inspiziert die Punktelemente,
beide Prüfbedingungen und Meldungen entsprechen dem Original.

## Herkunft

- [DMAV-Validierungsmodell dc99b2a](https://github.com/geostandards-ch/DMAV-Validierungsmodell/tree/dc99b2ae1995aed8b53794df31d386ee72a85351/models)
  liefert die Fach- und Validierungsmodelle in `upstream/dmav`, die KGK-Modelle
  sowie gemeinsam verwendete CHBase- und Funktionsmodelle. Der
  [Repositoryabgleich](../docs/fixpunkte.md) hält die Stände von ObjectPool,
  Math, Elements und den ergänzenden Abhängigkeiten fest.
- [Geowerkstatt 53fdc0e](https://github.com/geowerkstatt/DMAV_ilivalidator/tree/53fdc0e93c253520888475b85abc4d4dae8d72fa/repositories/dmav_V1_1)
  liefert das Vergleichsprofil einschliesslich der abweichenden Topologie,
  des internen Gemeindemodells und der Referenzquelle für das Ortsverzeichnis.
- [ilitools](http://models.ilitools.ch/contrib/) liefert
  `IliVRuntime_V1_0` und `IliVRefData_V1_0`, beide Version `2025-10-01`.
  Die Modelle dienen dem Vergleich. Eine automatische Referenzdatenauswahl
  erfolgt in diesem Paket nicht.
- [ilivalid-gwr dfea3a3](https://github.com/claeis/ilivalid-gwr/blob/dfea3a3d036013b8aca1a2bfc89dea607c333a3a/src/test/ili/IliValidGwr_V1_0.ili)
  liefert `IliValidGwr_V1_0`, Version `20250811`.
