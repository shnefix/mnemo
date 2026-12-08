#!/usr/bin/env bash
# Publishes the current commit as a GitHub release; phones offer it as an update.
# Usage: scripts/release.sh "First change, in plain words" "Second change" ...
# Each argument is one line under "What's new" in the app's update sheet.
set -euo pipefail
cd "$(dirname "$0")/.."
notes=""
for change in "$@"; do notes+="- $change"$'\n'; done
[ -n "$(git status --porcelain)" ] && { echo "Commit your changes first."; exit 1; }
code=$(git rev-list --count HEAD)
# Never publish a build that CI would reject: phones install releases without any other check.
./gradlew -q ktlintCheck :composeApp:desktopTest || { echo "Lint or tests failed: not publishing."; exit 1; }
# Signed with this computer's debug key, the same key as `installDebug`, so a release
# installs over the copies already on the phones. Keep ~/.android/debug.keystore backed up:
# without it, new versions can't update the installed app.
./gradlew -q :composeApp:assembleRelease -Pmnemo.signing=debug
apk=composeApp/build/outputs/apk/release/composeApp-release.apk
cp "$apk" "build/mnemo-$code.apk"
git push -q origin HEAD
gh release create "v$code" "build/mnemo-$code.apk" --title "Mnemo 0.1.$code" --notes "${notes:-Mnemo 0.1.$code}" --target "$(git rev-parse HEAD)"
echo "Published v$code"
