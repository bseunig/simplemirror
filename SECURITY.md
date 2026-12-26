# Sicherheit

## Eine Lücke melden

Bitte Sicherheitslücken **nicht** als öffentliches Issue melden, sondern vertraulich über GitHub:
[Security > Report a vulnerability](https://github.com/bseunig/simplemirror/security/advisories/new).

Hilfreich sind die Version (Startbildschirm > Über diese App), Gerät und Android-Version und eine Beschreibung, wie sich das Problem auslösen lässt. Bitte keine privaten Fotos mitschicken.

## Unterstützte Fassungen

Sicherheitsupdates gibt es nur für die jeweils neueste veröffentlichte Fassung. Die App sucht nicht selbst danach; automatische Updates sind über Obtainium möglich, siehe [README](README.md#installation-und-updates).

## Was Simple Mirror schützt

- Die App hat keine Internet-Berechtigung und fordert keinen Zugriff auf Kamera oder Speicher an. Sie sieht nur Fotos, die ausdrücklich ausgewählt oder aufgenommen wurden.
- Geöffnete Fotos liegen als Kopie im privaten Cache der App, vom Backup ausgenommen. Sie werden beim Schließen oder beim nächsten Start gelöscht.
- Exporte enthalten keine Metadaten der Originale, insbesondere keine GPS-Position. Sie liegen in der gemeinsamen Galerie und sind für andere Apps mit Fotozugriff sichtbar.
