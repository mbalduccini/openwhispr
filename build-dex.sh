#!/usr/bin/env bash
# Build the standalone ARM64 development app. No device is needed or modified.
set -euo pipefail
cd "$(dirname "$0")"
root=$PWD
case "$*" in
  --clean) clean=1 ;;
  '') clean=0 ;;
  *) echo "Usage: bash build-dex.sh [--clean]" >&2; exit 2 ;;
esac
mkdir -p .cache
exec 9>.cache/dex-build.lock
flock -n 9 || { echo "Another DeX build is running." >&2; exit 1; }
source "$root/scripts/dex-sdk.sh"
out=${DEX_OUTPUT_DIR:-"$HOME/Downloads/OpenWhispr-DeX"}
mkdir -p "$out"
out=$(realpath "$out")
export OPENWHISPR_APP_ENV=development OPENWHISPR_ANDROID_PACKAGE=com.gizmolabs.openwhispr.dev
export CI=1 EXPO_NO_TELEMETRY=1 SENTRY_DISABLE_AUTO_UPLOAD=true SENTRY_DISABLE_NATIVE_DEBUG_UPLOAD=true

cd openwhispr-mobile
# npm ci replaces node_modules, including its C++ intermediates. Reuse these
# between edits, but never carry an old lockfile or native patch across builds.
deps=$(sha256sum package.json package-lock.json .npmrc patches/*.patch | sha256sum)
if (( clean )) || [[ ! -x node_modules/.bin/expo || ! -f node_modules/.dex-inputs ||
                      $(cat node_modules/.dex-inputs) != "$deps" ]]; then
  npm ci --ignore-scripts --include=dev --no-fund --no-audit
  node_modules/.bin/patch-package --error-on-fail
  printf '%s\n' "$deps" > node_modules/.dex-inputs
fi
npm run test:security
npm run test:android-ui-isolation
node_modules/.bin/jest --runInBand --runTestsByPath \
  plugins/android-window/__tests__/withAndroidWindow.test.ts \
  src/android/__tests__/onboardingDarkTheme.test.tsx

prebuild=(--platform android --no-install)
if (( clean )); then prebuild+=(--clean); fi
node_modules/.bin/expo prebuild "${prebuild[@]}"
# Only touch the generated app resources. Android gives them precedence
# over the library's localized service labels.
res=android/app/src/main/res
sed -i 's#<string name="app_name">OpenWhispr</string>#<string name="app_name">OpenWhispr DeX</string>#' "$res/values/strings.xml"
for resource in modules/android-dictation/android/src/main/res/values*/strings.xml; do
  grep -q 'name="ow_insertion_label"' "$resource" || continue
  qualifier=$(basename "$(dirname "$resource")")
  mkdir -p "$res/$qualifier"
  echo '<resources><string name="ow_insertion_label">OpenWhispr DeX</string></resources>' > "$res/$qualifier/dex.xml"
done

cd android
export NODE_ENV=production
# A failed Sentry cleanup can leave a generated modules.json in the next build.
rm -f app/src/main/assets/modules.json
./gradlew --console=plain --no-parallel --max-workers=2 -I "$root/scripts/dex-native.gradle" \
  -PreactNativeArchitectures=arm64-v8a -Pandroid.enableMinifyInReleaseBuilds=false \
  -Pexpo.useLegacyPackaging=true \
  '-Dorg.gradle.jvmargs=-Xmx4608m -XX:MaxMetaspaceSize=1024m -XX:ActiveProcessorCount=8' \
  :android-dictation:testDebugUnitTest :app:assembleRelease

python3 "$root/scripts/dex-apk.py" "$tools" app/build/outputs/apk/release/app-release.apk "$out"
