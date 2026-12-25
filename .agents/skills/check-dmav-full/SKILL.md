---
name: check-dmav-full
description: Prüfe DMAV-Regeln und lokale FULL-Testpaare mit den richtigen Referenzdaten, Modellvarianten und der eingebetteten Validator-Distribution.
---

Lies [Testsuite](../../../testsuite/README.md) und [Build](../../../docs/entwicklung.md). Verwende das Standardprofil oder für die GWR-Regeln den lokalen SQLite-Testbestand.

1. Baue `./gradlew installDist`. Für lokale Änderungen am Validator verwende `--include-build ../interlis-validator` und bei Bedarf zusätzlich `--include-build ../interlis-compiler`.
2. Prüfe den verwendeten Validatorstand über `build/install/dmav/validator/bin/interlis-validator --version --json`. Starte `build/install/dmav/bin/dmav test CH031151` mit der betroffenen Regelkennung.
3. Vergleiche zulässiges und unzulässiges Beispiel samt dokumentierten Folgefehlern. Prüfe bei geänderten Referenzen die Zuordnung nach Topic und Scope und die Ausgabe ungeprüfter Regeln.
4. Führe bei Änderungen mehrerer Profile `./gradlew check benchmarkClasses` aus. Lass Originalmodelle und unveränderte FULL-Fälle erhalten.
