# Formula ex Machina – Android

Native Android-Version von Formula ex Machina (SonnerStudio) für Smartphones
und Tablets, gebaut am 2026-12-21 aus dem macOS-Original
(`SonnerStudio/Formula-ex-Machina`, Version 1.1.1).

## Umfang der Version 0.1.0

- **96 Formeln** in 9 Fachbereichen: die 78 Formeln des macOS-Katalogs plus
  18 neue Formeln zu **Eiformen** (Mathematik → Eiformen & Ovoide) und
  **Wirbeltrichtern** (Physik → Strömung & Wirbel).
- Jede Formel lässt sich nach jeder Variablen umstellen – symbolisch mit
  Lösungsweg, bei mehrfach vorkommenden Variablen numerisch.
- Live-Berechnung bei Eingabe, Einheitenwahl je Variable (u. a. Länge,
  Fläche, Volumen, Masse, Geschwindigkeit, Druck, Dichte, Zirkulation,
  Volumenstrom, Temperatur), Ergebnis kopierbar.
- Suche über Namen, Kategorien, Symbole und Gleichungen; Favoriten;
  letzte Formel und Eingaben bleiben gespeichert.
- **130 Sprachen** mit Flaggen wie in der macOS-Version (UI-Texte und
  Kategorien; Formel­namen überwiegend Englisch/Chinesisch/Französisch/
  Spanisch wie im Original).
- Smartphone: Liste → Detail. Tablet ab 840 dp Breite: zweispaltig.
- Eikontur (Hügelschäffer) und Wirbeltrichter-Profil (Rankine) werden
  live aus den Eingabewerten gezeichnet.
- Komplett offline, keine Berechtigungen, keine Konten.

## Bauen

Voraussetzung ist die Android-Toolchain unter
`~/workspace/android-toolchain` (JDK 17, Android SDK 34, Build-Tools).
Kein Gradle, kein AndroidX – reines Java:

```bash
./build.sh
```

Das Skript erzeugt zuerst `catalog.json` und `i18n.json` aus den
Swift-Quellen des geklonten Repositories (`../repo`) plus
`tools/new_formulas.json`, baut dann die APK und signiert sie mit dem
Debug-Schlüssel (`debug.keystore`, bleibt für Updates gleich).

Ergebnis: `FormulaExMachina-Android.apk`
(Paket `de.sonnerstudio.formulaexmachina`, minSdk 26, targetSdk 34).

## Tests

```bash
export JAVA_HOME=$HOME/workspace/android-toolchain/jdk-17.0.21.1+2
export PATH=$JAVA_HOME/bin:$PATH
javac -encoding UTF-8 -d build/test-classes \
  app/src/main/java/de/sonnerstudio/formulaexmachina/Engine.java \
  tests/EngineTest.java tests/CatalogCheck.java
java -cp build/test-classes EngineTest
java -cp build/test-classes CatalogCheck app/src/main/assets/catalog.json
```

Stand 2026-12-21: 39 Rechen-Tests bestanden; Katalogprüfung aller
96 Formeln mit 302 Zielvariablen (296 mit generischen Standardwerten,
die übrigen 6 mit realistischen Werten in den Rechen-Tests verifiziert).

## Struktur

- `app/src/main/java/de/sonnerstudio/formulaexmachina/Engine.java` –
  Parser, symbolischer Isolator, numerischer Löser (Port der Swift-Engine,
  erweitert um wissenschaftliche Schreibweise und Umkehrfunktionen).
- `.../Catalog.java` – Katalog, Sprachen, Einheiten.
- `.../MainActivity.java` – Oberfläche für Smartphone und Tablet.
- `.../ProfileView.java` – Ei- und Wirbeltrichter-Zeichnung.
- `tools/extract_catalog.py` – erzeugt die JSON-Assets aus den Swift-Quellen.
- `tools/new_formulas.json` – die 18 neuen Ei- und Wirbelformeln.
