# Arbeitsregeln für dmav-validation

- Prüfe Branch, Index und Arbeitsbaum. Erhalte fremde Änderungen. Lies die [Dokumentation](docs/README.md) zu den betroffenen Modellen.
- Halte Originalquellen samt Prüfsummen unverändert. Kennzeichne lokale Varianten mit eigener Identität und dokumentiere die Abweichung. Der Compiler bleibt streng.
- Verwende die öffentliche Validator-API. Allgemeine Sprachfunktionen liegen in interlis-validator. DMAV-Topologie und GWR sind getrennte Plugins. Vermeide Objektabfragen und Indexaufbau pro Funktionsaufruf.
- Prüfe Änderungen mit Java 25 und dem Gradle-Wrapper, gezielten JUnit-Tests und portablen FULL-Fällen. Bewahre ungeprüfte Regeln und Abbruch als eigene Ergebnisse. Netzwerkzugriffe auf Referenzdaten nur mit expliziter Freigabe.
- Teste gemeinsame Änderungen über [Composite Builds](docs/entwicklung.md). Die [FULL-Prüfung](.agents/skills/check-dmav-full/SKILL.md) beschreibt die Gegenprobe. Veröffentlichungen brauchen einen konkreten Auftrag und erfolgen über die CI.
