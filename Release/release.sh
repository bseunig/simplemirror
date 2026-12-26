#!/bin/zsh
# Baut, prüft und veröffentlicht eine signierte Fassung von Simple Mirror.
#
#   Release/release.sh             Tests, Release-APK und Prüfungen; Ergebnis in build/release/<Version>
#   Release/release.sh --publish   zeigt, was öffentlich wird, fragt nach und legt dann das GitHub-Release an
#
# Version und versionCode stehen in app/build.gradle.kts, die Versionshinweise in Release/notes/<Version>.md.

set -euo pipefail

readonly ROOT=${0:A:h:h}
readonly REPO=bseunig/simplemirror
readonly PACKAGE=de.benjaminseunig.simplemirror
# Android installiert Updates nur mit demselben Zertifikat. Ein anderer Schlüssel fällt hier auf statt erst beim Nutzer.
readonly CERT_FILE=$ROOT/Release/signing-cert.sha256
readonly VERSION=$(sed -nE 's/^val appVersionName = "(.*)"/\1/p' "$ROOT/app/build.gradle.kts")
readonly TAG=v$VERSION
readonly OUT=$ROOT/build/release/$VERSION
readonly APK=$OUT/SimpleMirror-$VERSION.apk
readonly NOTES=$ROOT/Release/notes/$VERSION.md
readonly SDK=${ANDROID_HOME:-$HOME/Library/Android/sdk}

step() { print -P "\n%B==> $*%b"; }
fail() { print -u2 "FEHLER: $*"; exit 1; }

check_apk() {
  local tools=("$SDK"/build-tools/*(n)) certs digest permissions analyzer=$SDK/cmdline-tools/latest/bin/apkanalyzer
  certs=$("$tools[-1]/apksigner" verify --print-certs "$APK" 2>/dev/null) || fail "Signatur der APK ungültig"
  # Die Angaben im Zertifikat stecken in jeder APK und lassen sich nachträglich nicht entfernen.
  print -r -- "$certs" | grep -qE 'certificate DN:.*(^|[ ,])(L|ST|STREET|EMAILADDRESS)=' \
    && fail "Das Zertifikat enthält Orts- oder Adressangaben, die mit der APK öffentlich würden. Neuer Schlüssel: siehe README, „Release signieren“"
  digest=$(print -r -- "$certs" | sed -nE 's/.*certificate SHA-256 digest: //p')
  if [[ ! -f $CERT_FILE ]]; then
    print -r -- "$digest" >"$CERT_FILE"
    fail "Fingerabdruck des Zertifikats erstmals in Release/signing-cert.sha256 abgelegt. Bitte committen und erneut starten."
  fi
  [[ $digest == "$(<"$CERT_FILE")" ]] || fail "Mit einem anderen Schlüssel signiert als in Release/signing-cert.sha256"
  permissions=$("$analyzer" manifest permissions "$APK" 2>/dev/null)
  [[ $permissions == "$PACKAGE.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION" ]] || fail "Unerwartete Berechtigungen: $permissions"
  [[ $("$analyzer" manifest debuggable "$APK" 2>/dev/null) == false ]] || fail "APK ist debuggable"
  [[ $("$analyzer" manifest version-name "$APK" 2>/dev/null) == "$VERSION" ]] || fail "APK enthält eine andere Version"
  print "OK  Signatur, Berechtigungen, Version"
}

[[ -n $VERSION ]] || fail "appVersionName nicht gefunden"
[[ -f $NOTES ]] || fail "Versionshinweise fehlen: Release/notes/$VERSION.md"

case ${1:-} in
  "")
    [[ -z $(git -C "$ROOT" status --porcelain) ]] || fail "Arbeitskopie enthält nicht committete Änderungen"
    step "Tests, Lint und Release-Build"
    (cd "$ROOT" && ./gradlew --console=plain -q lint testDebugUnitTest assembleRelease)
    rm -rf "$OUT" && mkdir -p "$OUT"
    cp "$ROOT/app/build/outputs/apk/release/SimpleMirror-$VERSION-release.apk" "$APK"
    step "APK prüfen"
    check_apk
    git -C "$ROOT" rev-parse HEAD >"$OUT/commit"
    print "APK:      $APK"
    print "SHA-256:  $(shasum -a 256 "$APK" | cut -d' ' -f1)"
    print "Veröffentlichen: Release/release.sh --publish"
    ;;
  --publish)
    step "Prüfen, was veröffentlicht wird"
    [[ -f $APK && -f $OUT/commit ]] || fail "Erst Release/release.sh ausführen"
    commit=$(<"$OUT/commit")
    check_apk
    [[ $(gh repo view "$REPO" --json visibility --jq .visibility) == PUBLIC ]] \
      || fail "$REPO ist nicht öffentlich (MPL 2.0: Quelltext muss bereitstehen)"
    relation=$(gh api "repos/$REPO/compare/$commit...main" --jq .status 2>/dev/null) || fail "Commit $commit ist noch nicht auf GitHub"
    [[ $relation == identical || $relation == ahead ]] || fail "Commit $commit ist nicht in main enthalten"
    gh release view "$TAG" -R "$REPO" >/dev/null 2>&1 && fail "$TAG gibt es schon"

    print "Version:  $VERSION"
    print "Commit:   $commit"
    print "SHA-256:  $(shasum -a 256 "$APK" | cut -d' ' -f1)"
    print "Release:  https://github.com/$REPO/releases/tag/$TAG"
    print "Änderungen:"; sed 's/^/  /' "$NOTES"
    read "answer?Öffentlich machen? Zum Bestätigen die Versionsnummer eingeben: "
    [[ $answer == "$VERSION" ]] || fail "Nicht bestätigt; nichts veröffentlicht"

    step "GitHub-Release"
    gh release create "$TAG" "$APK" -R "$REPO" --target "$commit" --title "Simple Mirror $VERSION" --notes-file "$NOTES"
    curl -fsSL --retry 5 --retry-all-errors "https://github.com/$REPO/releases/download/$TAG/${APK:t}" | cmp - "$APK" \
      || fail "Heruntergeladene APK weicht ab"
    print "Veröffentlicht und geprüft."
    ;;
  *) fail "Unbekannt: $1" ;;
esac
