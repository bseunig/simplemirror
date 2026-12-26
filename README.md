# Simple Mirror

Android-App für Spiegeleffekte und Foto-Collagen. Alles läuft lokal auf dem Gerät: Die App hat keine Internet-Berechtigung und kein Tracking, und sie speichert Exporte ohne die EXIF-Metadaten der Originale.

> **Vollständig mit Claude entwickelt.** Quelltext, Tests, Skripte und Dokumentation dieses Projekts hat Claude, das KI-Modell von Anthropic, in [Claude Code](https://claude.com/claude-code) geschrieben. Ein Mensch hat die fertige App getestet, den Code aber nicht geprüft. Mehr dazu unter [Entwicklung mit Claude](#entwicklung-mit-claude).

<p align="center">
  <img src="docs/screenshots/start.png" width="32%" alt="Startbildschirm mit den Bereichen Spiegeln und Collage">
  <img src="docs/screenshots/kaleidoskop.png" width="32%" alt="Spiegel-Editor mit Kaleidoskop, Musterleiste und Reglern">
  <img src="docs/screenshots/collage.png" width="32%" alt="Collage-Editor mit drei Bildern und Layout-Auswahl">
</p>

## Funktionen

**Spiegeln** – ein Foto aus der Galerie oder direkt von der Kamera:

- Muster: Links ↔ Rechts, Oben ↔ Unten, 4-fach, Nebeneinander, Übereinander, Raster, Kaleidoskop (3–16 Segmente), Rotation
- Zuschaltbarer Tunnel-Effekt (bis zu 20 Ebenen) für jedes Muster
- Export als JPEG in Originalauflösung, höchstens 24 Megapixel und 8192 px je Kante, berechnet auf der GPU

**Collage** – 2 bis 9 Fotos:

- 25 Raster-Vorlagen, passend zur Fotozahl
- Ausschnitt je Zelle verschieben und zoomen, Fotos tauschen oder ersetzen
- Seitenverhältnis, Innenabstand, Außenrand, Eckenradius und Hintergrundfarbe
- Export als JPEG mit 4096 px an der längeren Kante

## Voraussetzungen

Android 13 (API 33) oder neuer; die Effekte nutzen AGSL-Shader (`RuntimeShader`). Das Layout passt sich Querformat, Tablets und Foldables an.

## Installation und Updates

**Mit automatischen Updates:** [Obtainium](https://github.com/ImranR98/Obtainium) installiert Apps direkt aus ihren GitHub-Releases und hält sie aktuell.

1. In Obtainium eine App hinzufügen und `https://github.com/bseunig/simplemirror` als Quelle eintragen.
2. Simple Mirror **über Obtainium** installieren. Nur dann darf Obtainium spätere Fassungen ohne Rückfrage einspielen.
3. In den Einstellungen von Obtainium die stille Installation im Hintergrund einschalten.

**Von Hand:** die APK von den [Releases](https://github.com/bseunig/simplemirror/releases) laden, auf dem Gerät öffnen und die Installation aus dieser Quelle erlauben. Updates dann ebenso.

Simple Mirror sucht nicht selbst nach Updates, denn dafür bräuchte die App Zugriff auf das Internet. Android nimmt ein Update nur an, wenn es mit demselben Schlüssel signiert ist wie die installierte Fassung. Der SHA-256-Fingerabdruck des Zertifikats steht in [`Release/signing-cert.sha256`](Release/signing-cert.sha256).

## Nutzung

- **Spiegeln:** „Foto auswählen“ oder „Foto aufnehmen“, ein Muster antippen und die Regler anpassen. Ziehen auf der Vorschau verschiebt Achse bzw. Zentrum, Gedrückthalten zeigt das Original.
- **Collage:** „Collage erstellen“ und 2 bis 9 Fotos wählen. Ziehen verschiebt den Ausschnitt einer Zelle, zwei Finger zoomen. Antippen wählt eine Zelle zum Ersetzen aus. Lange drücken und auf eine andere Zelle ziehen tauscht zwei Fotos.
- **Speichern** legt das Ergebnis in `Bilder/SimpleMirror` ab. Die Originale bleiben unverändert.

## Bekannte Einschränkungen

- Oberfläche nur auf Deutsch
- Ausgabe nur als JPEG in sRGB; Ultra-HDR-Helligkeit geht verloren, transparente Stellen werden beim Spiegeln weiß
- Spiegeleffekte und Collagen lassen sich nicht in einem Schritt kombinieren; dafür das Ergebnis speichern und neu öffnen
- Kein Teilen-Dialog und kein Empfangen über „Teilen“ aus anderen Apps

## Berechtigungen

Simple Mirror fordert keine Berechtigungen an. Fotos kommen über die Fotoauswahl des Systems, Aufnahmen über die Kamera-App, gespeichert wird über `MediaStore` in den eigenen Ordner. Im Manifest steht nur `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`, die AndroidX für interne Zwecke ergänzt.

Ein geöffnetes Foto liegt als Kopie im geschützten Cache der App und wird beim Schließen oder beim nächsten Start gelöscht.

## Aus den Quellen bauen

Benötigt:

- JDK 17 oder neuer zum Starten; Gradle selbst läuft mit JDK 25 und lädt es bei Bedarf herunter
- Android SDK mit Plattform 37.2 (compileSdk). Der Pfad muss in `ANDROID_HOME` stehen oder als `sdk.dir=…` in `local.properties`; Android Studio legt diese Datei beim Öffnen des Projekts an.

```bash
git clone https://github.com/bseunig/simplemirror.git
cd simplemirror
export ANDROID_HOME=~/Library/Android/sdk   # Standardpfad unter macOS; Linux: ~/Android/Sdk
./gradlew assembleDebug                     # Debug-APK, applicationId mit Suffix .debug
./gradlew installDebug                      # auf verbundenem Gerät oder Emulator installieren
```

Tests:

```bash
./gradlew lint testDebugUnitTest      # Lint und JVM-Unit-Tests
./gradlew connectedDebugAndroidTest   # instrumentierte Tests, laufender Emulator nötig
```

### Release signieren

Keystore und Passwörter gehören **nicht** ins Repository.

1. Keystore einmalig außerhalb des Projekts anlegen. Die Angaben unter `-dname` stecken in jeder APK und sind öffentlich, daher keine persönlichen Daten eintragen:

   ```bash
   keytool -genkeypair -v -keystore ~/keys/simplemirror-release.jks -alias simplemirror \
       -keyalg RSA -keysize 4096 -validity 10000 -dname "CN=Simple Mirror"
   ```

2. Die vier Werte in `~/.gradle/gradle.properties` eintragen (im Home-Verzeichnis, nicht im Projekt):

   ```properties
   SIMPLEMIRROR_STORE_FILE=/Users/<name>/keys/simplemirror-release.jks
   SIMPLEMIRROR_STORE_PASSWORD=…
   SIMPLEMIRROR_KEY_ALIAS=simplemirror
   SIMPLEMIRROR_KEY_PASSWORD=…
   ```

3. `./gradlew assembleRelease` baut die signierte, mit R8 verkleinerte APK. `Release/release.sh` führt zusätzlich Tests und Prüfungen aus, `Release/release.sh --publish` veröffentlicht die geprüfte APK als GitHub-Release.

Den Keystore gut sichern: Ohne ihn lassen sich keine Updates für bereits installierte Fassungen erstellen.

## Entwicklung mit Claude

Simple Mirror ist vollständig mit Claude entstanden: App, Shader, Tests, Skripte und Dokumentation. Ein Mensch hat die fertige App getestet. Eine Prüfung des Codes durch Menschen hat nicht stattgefunden. Nicht von Claude stammen die unter [Lizenz](#lizenz) genannten Komponenten.

Gearbeitet wurde in Meilensteinen nach [SPEC.md](SPEC.md). Die Arbeitsregeln für Claude stehen in [CLAUDE.md](CLAUDE.md).

## Lizenz

Simple Mirror steht unter der [Mozilla Public License 2.0](LICENSE). Sicherheitslücken bitte wie in [SECURITY.md](SECURITY.md) beschrieben melden.

Simple Mirror enthält:

| Komponente | Lizenz |
| --- | --- |
| AndroidX mit Jetpack Compose und Material 3 | Apache License 2.0 |
| Kotlin-Standardbibliothek und Coroutines | Apache License 2.0 |
| Icons aus Material Symbols von Google (`app/src/main/res/drawable/ic_*.xml`, ohne `ic_launcher_*`) | Apache License 2.0 |
| Gradle Wrapper (nur im Repository, nicht in der App) | Apache License 2.0 |

Die Lizenztexte zeigt die App unter „Über diese App“.
