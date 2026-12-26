# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Projekt

„Simple Mirror“ – Android-App (Kotlin, Jetpack Compose, Material 3 Expressive) mit zwei unabhängigen Modi: **Spiegeln** (AGSL-Spiegeleffekte auf ein Foto) und **Collage** (mehrere Fotos in Raster-Vorlagen). Ein Modul `:app`, Paket `de.benjaminseunig.simplemirror`, minSdk 33 (wegen `RuntimeShader`), compileSdk 37.2, targetSdk 37.

**`SPEC.md` ist die verbindliche Grundlage.** Meilensteine (SPEC §12) nacheinander abarbeiten, jeden vor der Umsetzung planen, bei Unklarheiten oder Widersprüchen nachfragen statt Annahmen treffen. Nach jedem Meilenstein: bauen, im Emulator testen, Lint, committen. Code sparsam kommentieren.

Aktueller Stand: alle Meilensteine abgeschlossen, Version 1.1.1. Öffentliches Repository `bseunig/simplemirror` unter MPL-2.0: nichts Privates (Namen, Orte, Gerätenamen, Pfade, echte Fotos oder Koordinaten) in Dateien, Tests oder Commits.

## Befehle

```bash
./gradlew assembleDebug                 # Debug-APK bauen
./gradlew installDebug                  # auf Gerät/Emulator installieren
./gradlew testDebugUnitTest             # JVM-Unit-Tests
./gradlew testDebugUnitTest --tests "de.benjaminseunig.simplemirror.SomeTest"            # einzelne Testklasse
./gradlew testDebugUnitTest --tests "de.benjaminseunig.simplemirror.SomeTest.someMethod" # einzelner Test
./gradlew connectedDebugAndroidTest     # instrumentierte Tests (laufender Emulator nötig)
./gradlew connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=de.benjaminseunig.simplemirror.SomeTest
./gradlew lint                          # muss fehlerfrei sein
./gradlew assembleRelease               # benötigt Signier-Properties (s. u.)
Release/release.sh                      # Tests, Release-APK, Prüfung von Signatur und Berechtigungen
Release/release.sh --publish            # GitHub-Release nach Rückfrage; startet nur der Nutzer selbst
apkanalyzer manifest permissions app/build/outputs/apk/release/SimpleMirror-1.1.1-release.apk   # erwartet nur DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION
```

## Build-Besonderheiten

- AGP 9.x mit **eingebauter Kotlin-Unterstützung**: kein `org.jetbrains.kotlin.android`-Plugin hinzufügen; nur `kotlin.compose` ist zusätzlich angewendet.
- Alle Abhängigkeiten und Versionen über den Version Catalog `gradle/libs.versions.toml`.
- R8 wird über den `optimization { }`-Block im Release-Build-Typ konfiguriert; Keep-Regeln gibt es keine, nötige kämen nach `app/src/main/keepRules/` (nicht `proguard-rules.pro`).
- Configuration Cache ist aktiv (`gradle.properties`).
- R8: `optimization { enable = true }` ohne `packageScope`, damit auch der eigene Code optimiert wird. Versionsnummer steht einmal als `appVersionName` und bestimmt auch den APK-Namen.
- Neue Fassung: `appVersionName` und `versionCode` erhöhen, Hinweise in `Release/notes/<Version>.md`. Obtainium verteilt das GitHub-Release als Update; der Schlüssel muss gleich bleiben (`Release/signing-cert.sha256`). Kein Updater in der App, weil er `INTERNET` bräuchte.
- Release-Signierung liest `SIMPLEMIRROR_STORE_FILE`, `SIMPLEMIRROR_STORE_PASSWORD`, `SIMPLEMIRROR_KEY_ALIAS`, `SIMPLEMIRROR_KEY_PASSWORD` aus `~/.gradle/gradle.properties` – niemals Keystores oder Passwörter ins Repo. Fehlen sie, bricht nur der Release-Build (`preReleaseBuild`) mit Liste der fehlenden Namen ab. Debug-Build bekommt Suffix `.debug` an der applicationId.

## Harte Vorgaben (Details in SPEC)

- **Abhängigkeiten minimal** (SPEC §2): Kein Hilt/Dagger, Coil/Glide, Retrofit/OkHttp, Firebase, Navigation-Bibliothek, `material-icons-extended` (Icons als Vector Drawables importieren). Jede neue Abhängigkeit vorher begründen und nachfragen.
- **Berechtigungen** (SPEC §3): keine `INTERNET` (zusätzlich per `tools:node="remove"` im Manifest entfernen), keine `CAMERA`, keine Speicherberechtigungen. Bildauswahl über System-Photo-Picker, Kamera über `TakePicture` + `FileProvider`, Speichern über `MediaStore` (`IS_PENDING`). Exporte ohne EXIF der Originale.
- **UI-Texte auf Deutsch** in `strings.xml`, keine hartcodierten Texte; Struktur so, dass später nur eine englische `strings.xml` dazukommt.
- Die beiden Modi werden nie kombiniert (keine Spiegeleffekte in Collagen).

## Architektur (Zielbild, SPEC §6–8)

- Paketstruktur nach Funktion: `ui/{theme,start,editor,collage,components}`, `effect/` (Effekt-Modell, Standardwerte), `render/` (AGSL-Shader, Preview-/ExportRenderer), `collage/` (Layout-Katalog als reine Daten, Canvas-CollageRenderer), `image/` (Laden, Cache, MediaStore – von **beiden** Modi geteilt, nicht duplizieren).
- MVVM/UDF: `EditorViewModel` und `CollageViewModel` halten je einen unveränderlichen UI-State als `StateFlow`; UI sendet Events. Zustand (Cache-URIs, Muster/Layout, alle Parameter inkl. Zell-Ausschnitte) über `SavedStateHandle` sichern – Bitmaps werden nach Prozess-Tod neu dekodiert, nicht gespeichert.
- Navigation ohne Bibliothek (Zustand im ViewModel/`rememberSaveable`), Zurück über `BackHandler`/`PredictiveBackHandler`.
- **Ein einziger AGSL-Shader** implementiert alle Muster und den Tunnel als inverse Abbildung; Effekt-Typ und Parameter sind Uniforms. Quelle als `BitmapShader` mit `TileMode.MIRROR`. Vorschau über `drawWithCache` + `ShaderBrush`, Uniforms setzen statt Shader neu erzeugen. Export offscreen auf der GPU, max. 24 MP / 8192 px Kante, bei Fehler mit kleinerer Auflösung erneut versuchen.
- `RuntimeShader` funktioniert nur auf der GPU (Software-Canvas wirft `IllegalArgumentException`). Offscreen-Rendering für Export und Tests: `renderMirror` in `render/ExportRenderer.kt` über `Bitmap.createBitmap(picture, w, h, Bitmap.Config.HARDWARE)`. Der Weg `HardwareRenderer` + `RenderNode` → `ImageReader` lieferte im Emulator nur leere Pixel, ohne Fehlermeldung.
- Collage-Export dagegen per `android.graphics.Canvas` auf Software-Bitmap (längere Kante 4096 px), Fotos nacheinander nur in benötigter Auflösung dekodieren und sofort freigeben.
- Foto-Kopien im Cache (`cacheDir/source`, `cacheDir/collage`) werden beim Schließen eines Editors und beim Start ohne offenen Editor gelöscht, aber erst nach einem laufenden Export. Ladevorgänge im `CollageViewModel` laufen nacheinander (`enqueue`); nur eine neue Collage bricht den laufenden ab.
- Zurück: hebt in der Collage zuerst die Zellauswahl auf; bei ungespeicherten Änderungen fragt `SimpleMirrorApp` nach, sonst Predictive Back. Ungespeichert heißt `settings != baseline` im UI-State; `baseline` ist der Stand beim Öffnen bzw. letzten Speichern und liegt ebenfalls im `SavedStateHandle`.
- ViewModel-Tests sind instrumentiert (`androidTest/…/ui`): `Uri` und `Bitmap` lassen sich in JVM-Tests ohne Robolectric nicht erzeugen.
- `Bitmap.compress` verschluckt Schreibfehler; JPEGs daher nur über `writeJpeg` in `image/ImageRepository.kt` schreiben.
- Speicher: immer `ImageDecoder` mit `setTargetSize` und `setTargetColorSpace(sRGB)`; nie Originale unskaliert laden, kein `largeHeap`. EXIF-Ausrichtung macht `ImageDecoder` – nicht doppelt drehen. Bildarbeit nie auf dem Main-Thread.

## Projektregeln
- Grundlage ist SPEC.md. Bei Widersprüchen oder Unklarheiten nachfragen, nicht raten.
- Code sparsam kommentieren: nur wo es dem Verständnis dient, nie mehr Kommentar als Code.
- UI-Texte nur in res/values/strings.xml (Deutsch).
- Keine neuen Abhängigkeiten ohne Rückfrage. Niemals INTERNET-Berechtigung hinzufügen.
- Erkläre nach jeder größeren Änderung kurz, was die neuen Dateien tun.

## Befehle
- Bauen: ./gradlew assembleDebug
- Installieren im laufenden Emulator: ./gradlew installDebug
- Prüfen: ./gradlew lint testDebugUnitTest
- Instrumentierte Tests (Emulator muss laufen): ./gradlew connectedDebugAndroidTest
- Screenshot vom Emulator: adb exec-out screencap -p > /tmp/screen.png
