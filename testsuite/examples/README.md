# Lokale Konfigurationsbeispiele

Die folgenden Befehle gelten ab dem Verzeichnis der entpackten Distribution.
Die Testgemeinde 449 stammt aus der DMAV-Testsuite. Alle Referenzen liegen
lokal vor. Der Produktionsstarter kennt diesen Testkatalog nur, wenn
`--data-repository testsuite` angegeben ist.

## SOGIS

Der [Versuch 2-04](https://github.com/sogis/p-agi_ilivalidator_dmav/blob/6d68f94467f72d88394780d06b137ebd87adef4f/TESTS.md)
kombiniert eine globale Prüfauswahl und ein Mapping für Gemeinde und Topic.
Die [Originaldateien](sogis/upstream) verwenden DMAV 1.0, Gemeinde 2542
und eine grossgeschriebene UUID. Die ausführbaren Varianten
[fixpunkte.ini](sogis/fixpunkte.ini) und
[fixpunkte.mapping.xtf](sogis/fixpunkte.mapping.xtf) verwenden DMAV 1.1,
eine normgerechte BID und die lokale Toleranzstufen-Kennung.

```sh
bin/dmav validate --config testsuite/examples/sogis/fixpunkte.ini \
  --scope 449 --data-repository testsuite testsuite/datasets/FixpunkteKategorie3.xtf
```

Erwartet werden 119 geprüfte Objekte und Code 0. Mit `--scope 450` fehlt ein
Treffer. Das Ergebnis ist Code 5 ohne publizierte Fachbefunde.

## Geowerkstatt

Die [ursprüngliche Meta-Konfiguration](geowerkstatt/upstream/DMAV_V1_1_Validierung_MetaConfig_with_additional_rules.ini)
stammt aus [Geowerkstatt DMAV_ilivalidator](https://github.com/geowerkstatt/DMAV_ilivalidator/tree/53fdc0e93c253520888475b85abc4d4dae8d72fa/repositories/dmav_V1_1).
Der Validator lehnt das dort verwendete `skipBaskets` ab.
Die lokale Variante [meta.ini](geowerkstatt/meta.ini) erbt das strenge
Profil, bezieht das Mapping aus dem lokalen Katalog und verweist auf eine
eigene [Regeldatei](geowerkstatt/regeln.ini). Sie prüft die sechs Themen des
Standardprofils. Sie übernimmt weder das Überspringen von Baskets noch die
Deaktivierung der Prüfung degenerierter Kreisbögen.

```sh
data=testsuite/datasets
bin/dmav validate --config testsuite/examples/geowerkstatt/meta.ini \
  --data-repository testsuite --scope 449 \
  "$data/FixpunkteKategorie3.xtf" "$data/Toleranzstufen.xtf" \
  "$data/Nomenklatur.xtf" "$data/Einzelobjekte.xtf" \
  "$data/Bodenbedeckung.xtf" "$data/HoheitsgrenzenAV.xtf"
```

Der Lauf umfasst 6 848 Primärobjekte, 12 582 Grundstücksobjekte und
2 280 Einträge aus dem [BFS-Verzeichnis](../../docs/gemeinden.md).
Fehlende Fixpunktbestände führen zu Code 5 bei abgeschlossener Prüfung.
