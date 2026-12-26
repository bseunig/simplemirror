# SPEC – Simple Mirror (Android)

Stand: 26.12.2026 · Version der Spezifikation: 1.2 (Veröffentlichung auf GitHub)
Autor: Benjamin Seunig · Umsetzung mit Claude Code

> **Hinweis für Claude Code:** Diese Datei ist die verbindliche Grundlage. Arbeite die Meilensteine (Abschnitt 12) nacheinander ab, plane jeden Meilenstein vor der Umsetzung, und frage nach, wenn etwas unklar oder widersprüchlich ist, statt Annahmen zu treffen. Code sparsam kommentieren – nur dort, wo es für das Verständnis nötig ist.

---

## 1. Ziel

„Simple Mirror“ ist eine schlanke Android-App mit zwei voneinander unabhängigen Modi:

1. **Spiegeln:** Auf ein einzelnes Foto werden Spiegeleffekte angewendet.
2. **Collage:** Mehrere Fotos werden in einer Raster-Vorlage angeordnet.

Ergebnisse werden in der Galerie gespeichert. Die beiden Modi werden **nicht** kombiniert: Eine Collage hat keine Spiegeleffekte, das Spiegeln arbeitet immer mit einem einzelnen Foto.

### Nicht-Ziele
- Keine Spiegeleffekte innerhalb von Collagen, kein Spiegeln einer fertigen Collage in der App
- Keine freie Collage-Anordnung (Fotos frei drehen, überlappen), keine Sticker, Texte, Filter
- Kein Zuschneiden als eigene Funktion
- Keine Live-Kamera-Vorschau mit Echtzeit-Effekt
- Kein Video, keine GIFs
- Kein Teilen-Dialog, kein Empfangen über „Teilen mit…“ (evtl. spätere Version)
- Keine Netzwerkfunktionen, keine Analytics, keine Werbung, keine Crash-Reporter

## 2. Zielplattform und Tech-Stack

| Punkt | Festlegung |
|---|---|
| Primäres Gerät | Google Pixel 9 Pro, Android 17 (API 37) |
| `compileSdk` / `targetSdk` | 37 |
| `minSdk` | 33 (Android 13) – benötigt für `RuntimeShader` (AGSL) |
| Sprache | Kotlin (aktuelle stabile 2.4.x) |
| UI | Jetpack Compose (aktuelle stabile Compose-BOM), Material 3 |
| Design-System | Material 3 Expressive (`androidx.compose.material3` 1.5.x; falls 1.5.0 bei Umsetzung noch nicht stabil ist, bewusst den aktuellen RC verwenden und das im Commit vermerken) |
| Build | Gradle Kotlin DSL, Version Catalog (`gradle/libs.versions.toml`), Android Gradle Plugin 9.x mit eingebauter Kotlin-Unterstützung (kein separates `org.jetbrains.kotlin.android`-Plugin) |
| applicationId / Paket | `de.benjaminseunig.simplemirror` |
| Verteilung | Signierte Release-APK über GitHub-Releases (kein Play Store); automatische Updates über Obtainium statt durch die App selbst, damit sie ohne `INTERNET` auskommt |

**Abhängigkeiten minimal halten.** Erlaubt: Compose-BOM-Bibliotheken, `activity-compose`, `lifecycle-viewmodel-compose`, `lifecycle-runtime-compose`, `material3-adaptive` (bzw. Window-Size-Class-API), `core-ktx`, Test-Bibliotheken. Nicht verwenden: Hilt/Dagger, Coil/Glide, Retrofit/OkHttp, Firebase, Navigation-Bibliotheken (zwei Screens reichen ohne), `material-icons-extended` (stattdessen benötigte Material-Symbols-Icons als Vector Drawables ins Projekt importieren). Jede zusätzliche Abhängigkeit vorher begründen und nachfragen.

## 3. Datenschutz und Berechtigungen

- **Keine** `INTERNET`-Berechtigung. Zusätzlich im Manifest absichern:
  `<uses-permission android:name="android.permission.INTERNET" tools:node="remove" />`, damit keine Bibliothek sie per Manifest-Merge einschleust.
- **Keine** `CAMERA`-Berechtigung deklarieren (sonst schlägt `ACTION_IMAGE_CAPTURE` ohne erteilte Berechtigung mit `SecurityException` fehl).
- **Keine** Speicherberechtigungen (`READ_MEDIA_IMAGES` o. Ä.): Bildauswahl über den System-Photo-Picker, Speichern über `MediaStore` in den eigenen Ordner (ab API 29 berechtigungsfrei).
- Kein Tracking, keine Logs mit Bildinhalten oder Pfaden im Release-Build.
- `android:allowBackup="false"` (die App speichert keine eigenen Daten, die gesichert werden müssten).
- Exportierte Bilder enthalten **keine** EXIF-Metadaten des Originals (insbesondere kein GPS). Die Ausrichtung wird beim Dekodieren angewendet, daher ist kein Orientation-Tag nötig.

## 4. Funktionen

### 4.1 Bildquelle
1. **Galerie:** `ActivityResultContracts.PickVisualMedia` mit `ImageOnly`.
2. **Kamera:** `ActivityResultContracts.TakePicture` mit einer Ziel-URI aus einem `FileProvider` im Cache-Verzeichnis (`cacheDir/captures/`). Es wird die System-Kamera-App verwendet.
3. Nach erfolgreicher Auswahl wird die Quelle in das App-Cache-Verzeichnis kopiert (`cacheDir/source/`), damit sie auch nach Prozessneustart verfügbar ist. Alte Cache-Dateien beim Laden eines neuen Bildes löschen.
4. Unterstützte Formate: alles, was `ImageDecoder` lesen kann (JPEG, PNG, WebP, HEIF/HEIC, AVIF, DNG nicht nötig).

### 4.2 Muster (Effekt-Katalog)

Alle Muster werden als **inverse Abbildung** definiert: Für jeden Ausgabepunkt `p` wird berechnet, welcher Quellpunkt `q` gelesen wird. Koordinaten sind normiert auf `[0,1]²` bezogen auf die Bildgröße, Winkelberechnungen erfolgen seitenverhältnis-korrigiert. Quellpunkte außerhalb des Bildes werden gespiegelt wiederholt (Mirror-Tiling), damit nie leere Flächen entstehen.

| ID | Name (UI) | Beschreibung | Parameter |
|---|---|---|---|
| `ORIGINAL` | Original | Keine Veränderung | – |
| `MIRROR_H` | Links ↔ Rechts | Senkrechte Spiegelachse; eine Seite ist Vorlage, die andere ihr Spiegelbild | Achsposition x (0,1–0,9, Standard 0,5); Vorlage: links/rechts |
| `MIRROR_V` | Oben ↔ Unten | Waagerechte Spiegelachse | Achsposition y (0,1–0,9); Vorlage: oben/unten |
| `MIRROR_QUAD` | 4-fach | Beide Achsen; ein Quadrant ist Vorlage | Zentrum (x, y); Vorlage-Quadrant (4 Optionen) |
| `STRIPES_H` | Nebeneinander | N Streifen nebeneinander, abwechselnd gespiegelt, nahtlos | N = 2–6 (Standard 3); Ausschnitt-Position (welcher Bildstreifen als Vorlage dient, 0–1) |
| `STRIPES_V` | Übereinander | N Streifen übereinander, abwechselnd gespiegelt | N = 2–6 (Standard 3); Ausschnitt-Position |
| `GRID` | Raster | N × N Kacheln, abwechselnd horizontal und vertikal gespiegelt | N = 2–4 (Standard 2); Ausschnitt-Position (x, y) |
| `KALEIDOSCOPE` | Kaleidoskop | Radiale Spiegelung (Mandala): Polarwinkel wird in ein Segment der Breite π/N gefaltet und gespiegelt | Segmente N = 3–16 (Standard 6); Drehung (0–360°); Zentrum der Ausgabe (x, y); Quellzentrum (x, y); Zoom (0,5–2,0) |
| `ROTATION` | Rotation | Wie Kaleidoskop, aber ohne Spiegelung an den Segmentgrenzen (Windrad-Effekt) | wie `KALEIDOSCOPE` |

Formeln (Orientierung für die Umsetzung, Details dürfen abweichen, wenn das Ergebnis gleich ist):
- `MIRROR_H`, Vorlage links, Achse `a`: `q.x = p.x` für `p.x ≤ a`, sonst `q.x = 2a − p.x`.
- `STRIPES_H`: Streifenindex `i = floor(p.x · N)`, lokale Position `t = fract(p.x · N)`; bei ungeradem `i` wird `t = 1 − t`; `q.x = offset · (1 − 1/N) + t / N`.
- `KALEIDOSCOPE`: `d = p − center` (seitenverhältnis-korrigiert), `θ = atan2(d)`, `r = |d|`; `θ' = mod(θ − rot, 2π/N)`; falls `θ' > π/N`: `θ' = 2π/N − θ'`; `q = sourceCenter + r · zoom · (cos θ', sin θ')`.

### 4.3 Tunnel-Effekt (zuschaltbar zu jedem Muster)

Der Tunnel legt verkleinerte Kopien des **bereits gespiegelten** Ergebnisses ineinander, jeweils um ein Zentrum skaliert und optional gedreht.

| Parameter | Bereich | Standard |
|---|---|---|
| Ein/Aus | Schalter | Aus |
| Ebenen L | 1–20 | 6 |
| Skalierung s pro Ebene | 0,50–0,95 | 0,75 |
| Drehung φ pro Ebene | −45° bis +45° | 0° |
| Zentrum | (x, y) | Bildmitte |

Algorithmus (inverse Abbildung, vor dem Muster angewendet):
```
für i von L bis 0:
    q = c + R(−i·φ) · (p − c) / s^i
    wenn q innerhalb [0,1]²: verwende q, Abbruch
Ergebnis = Muster(q)
```
(Im Shader mit konstanter Schleifenobergrenze 20 und `break` umsetzen.)

### 4.4 Bedienung der Parameter
- Jedes Muster zeigt nur seine eigenen Parameter.
- Kontinuierliche Werte über **Slider**, diskrete Werte (N, Vorlage-Seite, Quadrant) über **Segmented Buttons / Button Groups**.
- Positionsparameter (Achse, Zentrum) zusätzlich **per Ziehen auf der Vorschau** veränderbar; während des Ziehens wird die Achse bzw. das Zentrum als dezente Hilfslinie/Markierung eingeblendet.
- Parameter bleiben pro Muster erhalten, wenn zwischen Mustern gewechselt wird.
- „Zurücksetzen“ setzt die Parameter des aktuellen Musters (und des Tunnels) auf Standard.
- Slider-Änderungen aktualisieren die Vorschau flüssig (Ziel: 60 fps auf dem Pixel 9 Pro).

### 4.5 Vorher/Nachher-Vergleich
- Gedrückt halten auf der Vorschau (oder eines Vergleichs-Buttons) zeigt das Original, Loslassen zeigt wieder das Ergebnis. Kurze Überblendung (≤ 150 ms).
- Wenn Ziehen für Positionsparameter aktiv ist, darf es keine Gestenkonflikte geben: Vergleich über Long-Press **ohne** Bewegung, Ziehen startet erst nach Bewegung über den Touch-Slop.

### 4.6 Export
- Button „Speichern“ in der oberen App-Leiste.
- Speichern als **JPEG, Qualität 95**, in `Pictures/SimpleMirror/` über `MediaStore` (`RELATIVE_PATH`, `IS_PENDING`-Muster).
- Dateiname: `SimpleMirror_yyyyMMdd_HHmmss.jpg`.
- Auflösung: Originalauflösung, aber **gedeckelt auf 24 Megapixel** und eine maximale Kantenlänge von 8192 px; größere Bilder werden proportional herunterskaliert.
- Farbraum der Ausgabe: sRGB.
- Während des Exports: Fortschrittsanzeige, Speichern-Button deaktiviert, UI bleibt bedienbar (kein ANR).
- Danach Snackbar „Gespeichert in Bilder/SimpleMirror“.
- Fehler (z. B. Speicher voll) werden verständlich als Snackbar gemeldet.

### 4.7 Collage-Modus

**Fotoauswahl**
- `ActivityResultContracts.PickMultipleVisualMedia(maxItems = 9)` mit `ImageOnly`, mindestens 2 Fotos. Keine Kamera-Aufnahme im Collage-Modus.
- Ausgewählte Fotos werden wie in 4.1 in den App-Cache kopiert (`cacheDir/collage/`).

**Layouts (Raster-Vorlagen)**
- Ein Layout ist eine Liste von Zellen, jede Zelle ein Rechteck in normierten Koordinaten `[0,1]²` (vor Abzug der Abstände). Layouts sind reine Daten (eine Kotlin-Liste), damit neue Vorlagen ohne Code-Änderung an anderer Stelle ergänzt werden können.
- Es werden nur Layouts angeboten, deren Zellanzahl der Zahl der gewählten Fotos entspricht.
- Mindestumfang:

| Fotos | Layouts |
|---|---|
| 2 | nebeneinander, übereinander, 2/3 + 1/3 nebeneinander |
| 3 | drei Spalten, drei Zeilen, 1 groß links + 2 rechts, 1 groß oben + 2 unten |
| 4 | 2 × 2, vier Spalten, 1 groß oben + 3 unten, 1 groß links + 3 rechts |
| 5 | 2 oben + 3 unten, 1 groß Mitte + 4 Ecken-Spalten (2 links, 2 rechts), 1 groß links + 4 rechts (2 × 2) |
| 6 | 2 × 3, 3 × 2, 1 groß + 5 (L-Form) |
| 7 | 3 oben + 1 Mitte breit + 3 unten, 1 groß links + 6 rechts (2 × 3) |
| 8 | 4 × 2, 2 × 4, Zeilen mit 3 + 2 + 3 Fotos |
| 9 | 3 × 3, Zeilen mit 2 + 3 + 4 Fotos, Zeilen mit 4 + 1 (breit) + 4 Fotos |

**Bearbeitung der Zellen**
- Jedes Foto füllt seine Zelle vollständig („Cover“), der sichtbare Ausschnitt ist per Ziehen verschiebbar und per Pinch zoombar (Zoom 1×–4×; kleiner als „Cover“ ist nicht möglich, damit keine Lücken entstehen).
- Zelle antippen wählt sie aus (sichtbare Markierung). Aktionen für die gewählte Zelle: **Foto ersetzen** (Photo Picker, ein Foto), **Ausschnitt zurücksetzen**.
- Fotos tauschen: Zelle lange drücken und auf eine andere Zelle ziehen.
- Fotos hinzufügen/entfernen: über „Fotos ändern“ (Mehrfachauswahl erneut öffnen, Auswahl ersetzt die bisherige). Passt das aktuelle Layout danach nicht mehr, wird das erste passende Layout gewählt.

**Gestaltung**

| Parameter | Bereich | Standard |
|---|---|---|
| Seitenverhältnis | 1:1, 4:5, 3:4, 2:3, 9:16, 4:3, 16:9 | 1:1 |
| Innenabstand (zwischen Zellen) | 0–10 % der kürzeren Kante | 1,5 % |
| Außenrand | 0–10 % der kürzeren Kante | 1,5 % |
| Eckenradius der Zellen | 0–15 % der kürzeren Kante | 0 % |
| Hintergrundfarbe | Vorgaben (Weiß, Schwarz, Grautöne, 6 Farben aus dem aktuellen Farbschema) + eigene Farbe über einen einfachen HSV-Farbwähler | Weiß |

Abstände und Radius werden relativ zur Ausgabegröße gespeichert, damit Vorschau und Export identisch aussehen.

**Export**
- JPEG, Qualität 95, in `Pictures/SimpleMirror/`, Dateiname `SimpleMirror_Collage_yyyyMMdd_HHmmss.jpg`, ohne EXIF-Metadaten der Originale.
- Ausgabegröße: längere Kante **4096 px**, kürzere Kante aus dem Seitenverhältnis (z. B. 1:1 → 4096 × 4096 ≈ 16,8 MP).
- Rendering per `android.graphics.Canvas` auf ein Software-Bitmap (kein Shader nötig): Hintergrund füllen, je Zelle auf das abgerundete Rechteck clippen und den Ausschnitt mit Filterung zeichnen.
- Jedes Foto wird für den Export nur in der Auflösung dekodiert, die seine Zelle bei aktuellem Zoom tatsächlich braucht, und direkt nach dem Zeichnen freigegeben.
- Fortschritt, Fehlerbehandlung und Snackbar wie in 4.6.

## 5. UI/UX

### 5.1 Screens
1. **Start:** App-Name, kurzer Untertitel und zwei klar getrennte Bereiche:
   - **Spiegeln:** „Foto auswählen“ (Galerie) und „Foto aufnehmen“ (Kamera)
   - **Collage:** „Collage erstellen“ (Mehrfachauswahl, 2–9 Fotos)

   Darunter „Über diese App“: Version, Herkunft, Link zum Quelltext (öffnet den Browser) und Lizenztexte.

   Optional ein dezentes, generiertes Mandala-Motiv als Dekoration (aus dem eigenen Shader, kein Fremd-Asset).
2. **Spiegel-Editor:**
   - Obere App-Leiste: Zurück, Titel des Musters, „Zurücksetzen“, „Speichern“.
   - Vorschau: Ergebnisbild, vollständig sichtbar (Fit), Hintergrund `surfaceContainerLowest`.
   - Musterleiste: horizontale Liste mit **Live-Thumbnails** (das aktuelle Foto in klein mit dem jeweiligen Muster), ausgewähltes Muster hervorgehoben.
   - Parameterbereich: Slider/Buttons des aktuellen Musters, darunter Tunnel-Schalter mit eigenen Parametern (aufklappbar).
3. **Collage-Editor:**
   - Obere App-Leiste: Zurück, Titel „Collage“, „Fotos ändern“, „Speichern“.
   - Vorschau: Collage im gewählten Seitenverhältnis, vollständig sichtbar; Zellen direkt bedienbar (4.7).
   - Unterer Bereich mit zwei Reitern bzw. Segmented Buttons: **Layout** (horizontale Liste mit schematischen Layout-Vorschauen, passend zur Fotozahl) und **Gestaltung** (Seitenverhältnis, Abstände, Radius, Hintergrundfarbe).
   - Bei ausgewählter Zelle erscheint eine kleine Floating Toolbar mit „Ersetzen“ und „Ausschnitt zurücksetzen“.

### 5.2 Design
- Material 3 Expressive: `MaterialExpressiveTheme` (bzw. `MaterialTheme` mit `MotionScheme.expressive()`, je nach API-Stand), Expressive-Komponenten (Button Groups, Floating Toolbar o. Ä.), wo sinnvoll.
- **Dynamic Color** (Farben aus dem Wallpaper), Fallback-Farbschema mit eigener Akzentfarbe für den Fall, dass Dynamic Color nicht verfügbar ist.
- Hell- und Dunkelmodus nach Systemeinstellung.
- Edge-to-edge mit korrekten Insets (Statusleiste, Navigationsleiste, Display-Cutout).
- Predictive Back (Zurück-Geste mit Vorschau) unterstützen.
- Adaptives App-Icon inklusive **monochromer Ebene** für themenbasierte Icons. Motiv: abstraktes, symmetrisches Spiegel-/Kaleidoskop-Symbol (eigenes Design, keine fremden Marken).
- Mindest-Touch-Fläche 48 dp, `contentDescription` für alle Icons, Slider mit Wertansage für TalkBack.
- UI-Texte auf **Deutsch** in `strings.xml`, so aufgebaut, dass eine englische Übersetzung später nur eine weitere `strings.xml` erfordert. Keine hartcodierten Texte.

### 5.3 Adaptives Layout
Steuerung über Window-Size-Klassen (`currentWindowAdaptiveInfo()` o. Ä.), nicht über Gerätetyp:
- **Compact Breite (Handy hochkant):** Vorschau oben, Musterleiste und Parameter darunter (Parameter ggf. als ausklappbares Bottom-Panel).
- **Medium/Expanded Breite (Querformat, Tablet, Foldable aufgeklappt):** Vorschau links, Musterliste und Parameter als Seitenleiste rechts.
- Keine feste Orientierung im Manifest (ab targetSdk 37 auf großen Displays ohnehin ignoriert).
- Konfigurationswechsel (Drehen, Fenstergröße, Dark Mode) ohne Zustandsverlust.

## 6. Architektur

- Ein Gradle-Modul `:app`, Paketstruktur nach Funktion:
  ```
  de.benjaminseunig.simplemirror
  ├── MainActivity.kt
  ├── ui/
  │   ├── theme/
  │   ├── start/       StartScreen
  │   ├── editor/      EditorScreen, EditorViewModel, Komponenten (Spiegeln)
  │   ├── collage/     CollageScreen, CollageViewModel, Komponenten
  │   └── components/
  ├── effect/          Effekt-Modell (EffectType, Parameter-Klassen), Standardwerte
  ├── render/          AGSL-Shader, PreviewRenderer, ExportRenderer
  ├── collage/         Layout-Katalog (Daten), CollageRenderer (Canvas-Export)
  └── image/           Laden/Dekodieren, Cache, Speichern (MediaStore) – von beiden Modi genutzt
  ```
- **MVVM / Unidirectional Data Flow:** `EditorViewModel` und `CollageViewModel` halten jeweils einen unveränderlichen UI-State als `StateFlow`; UI sendet Events (z. B. `SelectEffect`, `UpdateParam`, `ToggleTunnel`, `SelectLayout`, `UpdateCellTransform`, `SwapCells`, `Save`).
- Zustand (Quell-URIs im Cache, gewähltes Muster bzw. Layout, alle Parameter inkl. Ausschnitt je Zelle) über `SavedStateHandle` sichern, sodass Prozess-Tod und Neustart den jeweiligen Editor wiederherstellen (Bitmaps werden neu dekodiert, nicht gespeichert).
- Laden, Cache und Speichern liegen gemeinsam in `image/` und werden von beiden Modi genutzt, nicht dupliziert.
- Navigation zwischen Start und den Editoren ohne Navigation-Bibliothek (Zustand im ViewModel bzw. `rememberSaveable`), Zurück über `BackHandler`/`PredictiveBackHandler`.
- Bild-Operationen (Dekodieren, Export) laufen in Coroutines auf `Dispatchers.Default`/`IO`, nie auf dem Main-Thread.

## 7. Rendering

### 7.1 Ein Shader für alles
- Ein AGSL-Shader (`RuntimeShader`) implementiert alle Muster und den Tunnel; der Effekt-Typ und die Parameter werden als Uniforms übergeben.
- Das Quellbild wird als `BitmapShader` mit linearer Filterung als `uniform shader` übergeben. Spiegel-Wiederholung über `Shader.TileMode.MIRROR`.
- Die Shader-Datei liegt als String-Konstante oder als Raw-Ressource (`res/raw/mirror.agsl`) im Projekt.

### 7.2 Vorschau
- Arbeitskopie des Bildes mit max. 2048 px Kantenlänge (für die Vorschau) und ca. 256 px (für die Muster-Thumbnails).
- Zeichnen in Compose über `Modifier.drawWithCache` + `ShaderBrush(runtimeShader)`; Uniforms bei Parameteränderung setzen, ohne den Shader neu zu erzeugen.

### 7.3 Export
- Quellbild in Exportauflösung (≤ 24 MP) neu dekodieren.
- Rendern des Shaders in voller Auflösung offscreen über GPU: `Picture` → `Bitmap.createBitmap(…, Bitmap.Config.HARDWARE)` → Kopie als `ARGB_8888` → JPEG.
- GPU-Texturlimit beachten: maximale Kantenlänge 8192 px nicht überschreiten. Falls Rendering trotzdem fehlschlägt, mit kleinerer Auflösung erneut versuchen und dies dem Nutzer mitteilen.
- Alle großen Bitmaps nach Verwendung sofort freigeben (`recycle()` bzw. Referenzen lösen).

## 8. Speicher und Performance

- Bilder **immer** mit `ImageDecoder` und `setTargetSize(...)` dekodieren – nie das 50-MP-Original unskaliert laden (8160 × 6144 × 4 Byte ≈ 200 MB).
- Dekodieren mit `setTargetColorSpace(sRGB)`, um Farbabweichungen zwischen Display-P3-/Ultra-HDR-Fotos und dem sRGB-Export zu vermeiden. Ultra-HDR-Gainmaps werden ignoriert (Ausgabe ist SDR) – das ist beabsichtigt.
- EXIF-Ausrichtung wird von `ImageDecoder` angewendet; nicht doppelt drehen.
- Gleichzeitig im Speicher höchstens: Vorschau-Bitmap, Thumbnail-Bitmap; beim Export zusätzlich Export-Quelle und Export-Ziel. Kein `android:largeHeap`.
- Muster-Thumbnails nicht für jede Slider-Bewegung neu berechnen, sondern nur bei Musterwechsel oder Bildwechsel (bzw. gedrosselt).
- **Collage:** Bis zu neun Fotos gleichzeitig – jedes Foto für die Vorschau mit max. 1024 px Kantenlänge dekodieren (9 × 1024 × 768 × 4 Byte ≈ 28 MB). Für den Export nacheinander statt gleichzeitig dekodieren (siehe 4.7). Das Zielbild mit 4096 × 4096 belegt ca. 67 MB.

## 9. Fehlerfälle

| Fall | Verhalten |
|---|---|
| Nutzer bricht Auswahl/Kamera ab | Zurück zum Start, keine Meldung |
| Collage: nur 1 Foto ausgewählt | Hinweis „Bitte mindestens 2 Fotos auswählen.“, Auswahl erneut anbieten |
| Collage: einzelnes Foto nicht dekodierbar | Collage mit den übrigen öffnen, Snackbar mit Anzahl der übersprungenen Fotos |
| Bild nicht dekodierbar | Snackbar „Dieses Bild kann nicht geöffnet werden.“ |
| Kamera-App nicht vorhanden | Kamera-Button ausblenden oder Snackbar |
| Speichern schlägt fehl | Snackbar mit kurzer Ursache, unvollständigen MediaStore-Eintrag löschen |
| GPU-Export schlägt fehl | Erneuter Versuch mit reduzierter Auflösung, Hinweis an Nutzer |

## 10. Build und Release

- Build-Typen: `debug` (Suffix `.debug` an der applicationId, damit Debug- und Release-Version parallel installierbar sind) und `release`.
- `release`: R8 für den gesamten Code samt Entfernen ungenutzter Ressourcen (`optimization { enable = true }`); Keep-Regeln nur falls nötig.
- Signierung: `signingConfigs.release` liest Pfad, Alias und Passwörter aus Gradle-Properties (`SIMPLEMIRROR_STORE_FILE`, `SIMPLEMIRROR_STORE_PASSWORD`, `SIMPLEMIRROR_KEY_ALIAS`, `SIMPLEMIRROR_KEY_PASSWORD`), die in `~/.gradle/gradle.properties` **außerhalb des Repos** liegen. Fehlen sie, baut `assembleRelease` mit einer klaren Fehlermeldung ab – keine Passwörter im Repo.
- `.gitignore` muss `*.jks`, `*.keystore`, `local.properties`, `keystore.properties` enthalten.
- Versionierung: `versionName` nach SemVer (`1.0.0`), `versionCode` ganzzahlig steigend.
- `Release/release.sh` baut und prüft die Release-APK (`SimpleMirror-<versionName>.apk`), `--publish` veröffentlicht sie nach Rückfrage als GitHub-Release. Das Signaturzertifikat enthält keine persönlichen Angaben und bleibt über alle Fassungen gleich.

## 11. Qualität und Tests

- **Unit-Tests (JVM):** Parametervalidierung und Standardwerte, Berechnung der Exportauflösung (24-MP-Deckel, 8192-px-Grenze, Seitenverhältnis), Dateinamen-Erzeugung, Zustandsänderungen im ViewModel.
- **Instrumentierte Tests (Emulator):** Export-Renderer mit kleinem Testbild – z. B. bei `MIRROR_H` mit Achse 0,5 müssen gespiegelte Pixelpaare (nahezu) gleich sein; bei `KALEIDOSCOPE` mit N Segmenten Rotationssymmetrie um 360°/N prüfen. Collage-Renderer mit einfarbigen Testbildern: Jede Zelle hat die erwartete Farbe, Abstände haben die Hintergrundfarbe.
- **Unit-Tests Collage:** Jedes Layout im Katalog hat genau so viele Zellen wie angegeben, Zellen überlappen nicht und decken ohne Abstände die Fläche `[0,1]²` vollständig ab; Berechnung der Zellrechtecke mit Abständen und Seitenverhältnis; Begrenzung des Ausschnitts (kein Zoom unter „Cover“).
- `./gradlew lint` ohne Fehler; Warnungen bewerten.
- Prüfen, dass die Release-APK keine Berechtigungen enthält außer ggf. systembedingten (z. B. `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`): `apkanalyzer manifest permissions`.

## 12. Meilensteine

Nach jedem Meilenstein: bauen, im Emulator testen, Lint, committen.

1. **M1 – Grundgerüst:** Projekt aufräumen, Paketstruktur, Theme (Expressive, Dynamic Color, Hell/Dunkel), Edge-to-edge, Start-Screen, Photo Picker und Kamera-Aufnahme, Bild im Editor anzeigen (noch ohne Effekt). Manifest-Absicherung (Abschnitt 3).
2. **M2 – Renderer + einfache Spiegelungen:** AGSL-Shader, Vorschau-Rendering, `ORIGINAL`, `MIRROR_H`, `MIRROR_V`, `MIRROR_QUAD`, Slider und Ziehen auf der Vorschau, Vorher/Nachher.
3. **M3 – Mehrfach und radial:** `STRIPES_H`, `STRIPES_V`, `GRID`, `KALEIDOSCOPE`, `ROTATION`, Musterleiste mit Live-Thumbnails.
4. **M4 – Tunnel:** Tunnel-Effekt mit allen Parametern, kombinierbar mit jedem Muster.
5. **M5 – Export:** GPU-Export in hoher Auflösung, MediaStore, Fortschritt, Fehlerbehandlung, instrumentierte Tests.
6. **M6 – Collage-Grundlage:** Start-Screen um den Collage-Bereich erweitern, Mehrfachauswahl, Layout-Katalog mit Unit-Tests, Collage-Vorschau, Layout-Wechsel, Ausschnitt je Zelle verschieben/zoomen.
7. **M7 – Collage-Gestaltung und Export:** Seitenverhältnis, Abstände, Radius, Hintergrundfarbe inkl. Farbwähler, Fotos tauschen/ersetzen/ändern, Canvas-Export, instrumentierter Test.
8. **M8 – Adaptiv und Feinschliff:** Layouts für alle Window-Size-Klassen (beide Editoren), Zustandserhalt (Drehen, Prozess-Tod), Animationen (Expressive Motion), App-Icon, Barrierefreiheit, Strings.
9. **M9 – Release:** Signierung, R8, Release-Build, Berechtigungsprüfung, README.

## 13. Akzeptanzkriterien (Version 1.0)

- [ ] Foto aus Galerie und per Kamera lässt sich öffnen, auch ein 50-MP-Foto, ohne Absturz oder spürbares Ruckeln.
- [ ] Alle Muster aus 4.2 und der Tunnel aus 4.3 funktionieren, Parameter reagieren flüssig.
- [ ] Vorher/Nachher funktioniert ohne Konflikt mit dem Ziehen.
- [ ] Export erzeugt ein JPEG in `Bilder/SimpleMirror` mit korrekter Ausrichtung, ohne EXIF-Metadaten des Originals, max. 24 MP.
- [ ] Collage mit 2–9 Fotos: alle Layouts aus 4.7 wählbar, Ausschnitt je Zelle verschiebbar/zoombar, Fotos tausch- und ersetzbar.
- [ ] Seitenverhältnis, Abstände, Eckenradius und Hintergrundfarbe wirken in Vorschau und Export identisch.
- [ ] Collage-Export mit neun 50-MP-Fotos läuft ohne Absturz durch.
- [ ] Die Release-APK fordert keine INTERNET-, Kamera- oder Speicherberechtigung an.
- [ ] Drehen, Dark-Mode-Wechsel und Prozess-Tod verlieren den Bearbeitungszustand nicht.
- [ ] Layout funktioniert auf Pixel 9 Pro (hoch/quer) und auf einem Tablet-/Foldable-Emulator.
- [ ] Lint ohne Fehler, alle Tests grün.

## 14. Offene Punkte / spätere Versionen

- Teilen-Dialog und „Teilen mit…“-Empfang
- Seitenverhältnis wählbar (1:1, 4:5, 9:16)
- Formatwahl PNG/WebP
- Englische Übersetzung
- Weitere Muster (z. B. Dreiecks-/Hexagon-Kaleidoskop)
- Collage: freie Anordnung, weitere Layouts, Kamera-Aufnahme direkt in eine Zelle
- Übergabe einer fertigen Collage an den Spiegel-Modus (heute nur über Speichern und erneutes Öffnen)
