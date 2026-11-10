# Simple Mirror

Android-App für Spiegeleffekte und Foto-Collagen. Alles läuft lokal auf dem Gerät: Die App hat keine Internet-Berechtigung, kein Tracking und speichert Exporte ohne die EXIF-Metadaten der Originale.

## Funktionen

**Spiegeln** – ein Foto aus der Galerie oder direkt von der Kamera:

- Muster: Links ↔ Rechts, Oben ↔ Unten, 4-fach, Nebeneinander, Übereinander, Raster, Kaleidoskop (3–16 Segmente), Rotation
- Zuschaltbarer Tunnel-Effekt (bis zu 20 Ebenen) für jedes Muster
- Achse bzw. Zentrum per Ziehen auf der Vorschau verschieben; Gedrückthalten zeigt das Original
- Export als JPEG in voller Auflösung (höchstens 24 Megapixel), berechnet auf der GPU

**Collage** – 2 bis 9 Fotos:

- 25 Raster-Vorlagen, passend zur Fotozahl
- Ausschnitt je Zelle verschieben und zoomen, Fotos tauschen (lange drücken und ziehen) oder ersetzen
- Seitenverhältnis, Innenabstand, Außenrand, Eckenradius und Hintergrundfarbe
- Export als JPEG mit 4096 px an der längeren Kante

Exporte landen in `Bilder/SimpleMirror`.

## Voraussetzungen

- Android 13 (API 33) oder neuer – die Effekte nutzen AGSL-Shader (`RuntimeShader`)
- Entwickelt für das Pixel 9 Pro mit Android 17; das Layout passt sich Querformat, Tablets und Foldables an

## Berechtigungen

Die Release-APK fordert keine Berechtigungen an. Fotos kommen über den System-Photo-Picker, die Kamera über die Kamera-App des Systems, gespeichert wird über `MediaStore` in den eigenen Ordner. Die einzige Berechtigung im Manifest ist `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`, die das Build-System automatisch für interne Zwecke ergänzt.

Prüfen:

```bash
apkanalyzer manifest permissions app/build/outputs/apk/release/SimpleMirror-1.0.0-release.apk
```

## Bauen

Benötigt JDK 17 oder neuer und das Android SDK (compileSdk 37). Gradle lädt der Wrapper selbst.

```bash
./gradlew assembleDebug        # Debug-APK, applicationId mit Suffix .debug
./gradlew installDebug         # auf verbundenem Gerät oder Emulator installieren
```

Debug- und Release-Version lassen sich parallel installieren.

## Release signieren

Keystore und Passwörter gehören **nicht** ins Repository (`*.jks`, `*.keystore` und `keystore.properties` sind in `.gitignore`).

1. Keystore einmalig anlegen, z. B. außerhalb des Projekts:

   ```bash
   keytool -genkeypair -v -keystore ~/keys/simplemirror.jks -alias simplemirror \
       -keyalg RSA -keysize 4096 -validity 10000
   ```

2. Die vier Werte in `~/.gradle/gradle.properties` eintragen (Datei liegt im Home-Verzeichnis, nicht im Projekt):

   ```properties
   SIMPLEMIRROR_STORE_FILE=/Users/<name>/keys/simplemirror.jks
   SIMPLEMIRROR_STORE_PASSWORD=…
   SIMPLEMIRROR_KEY_ALIAS=simplemirror
   SIMPLEMIRROR_KEY_PASSWORD=…
   ```

3. Release bauen:

   ```bash
   ./gradlew assembleRelease
   ```

   Ergebnis: `app/build/outputs/apk/release/SimpleMirror-1.0.0-release.apk`, mit R8 verkleinert und optimiert. Fehlt eine der Properties, bricht der Build mit einer Meldung ab, die die fehlenden Namen nennt.

Den Keystore sicher aufbewahren: Ohne ihn lassen sich keine Updates installieren, die eine bereits installierte Version ersetzen.

## Installieren

Die App wird per Sideloading verteilt, nicht über den Play Store:

```bash
adb install app/build/outputs/apk/release/SimpleMirror-1.0.0-release.apk
```

Alternativ die APK aufs Gerät kopieren und dort öffnen (Installation aus unbekannten Quellen für die jeweilige App erlauben).

## Tests

```bash
./gradlew lint testDebugUnitTest      # Lint und JVM-Unit-Tests
./gradlew connectedDebugAndroidTest   # instrumentierte Tests, laufender Emulator nötig
```

Die instrumentierten Tests prüfen unter anderem die Symmetrie der Spiegel-Shader auf der GPU, den Export in voller Auflösung und den Collage-Renderer mit einfarbigen Testbildern.

## Technik

Kotlin, Jetpack Compose, Material 3 Expressive mit Dynamic Color. Ein einziger AGSL-Shader berechnet alle Muster und den Tunnel; die Vorschau und der Export nutzen denselben Shader. Collagen werden per `Canvas` auf ein Bitmap gezeichnet, wobei jedes Foto nur in der benötigten Auflösung geladen wird.

Die verbindliche Spezifikation steht in [SPEC.md](SPEC.md).
