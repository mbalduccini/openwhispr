#!/usr/bin/env bash
# Sourced by build-dex.sh. All SDK changes are side-by-side installs.
export ANDROID_HOME="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}}"
export ANDROID_SDK_ROOT="$ANDROID_HOME"
export ANDROID_NDK_HOME="$ANDROID_HOME/ndk/27.1.12297006"
if [[ -z ${JAVA_HOME:-} ]]; then
  compiler=$(command -v javac) || { echo 'Install JDK 17.' >&2; exit 1; }
  JAVA_HOME=$(dirname "$(dirname "$(readlink -f "$compiler")")")
  export JAVA_HOME
fi
export PATH="$JAVA_HOME/bin:$PATH"

[[ "$("$JAVA_HOME/bin/javac" -version 2>&1)" == "javac 17."* ]] ||
  { echo 'Set JAVA_HOME to a JDK 17 installation.' >&2; exit 1; }
[[ "$(node -p 'process.versions.node.split(".")[0]')" == 24 ]] ||
  { echo 'Node.js 24 is required.' >&2; exit 1; }

tools="$ANDROID_HOME/build-tools/36.0.0"
missing=()
[[ -f "$ANDROID_HOME/platforms/android-36/android.jar" ]] || missing+=('platforms;android-36')
[[ -x "$tools/apksigner" && -x "$tools/aapt" ]] || missing+=('build-tools;36.0.0')
[[ -f "$ANDROID_NDK_HOME/build/cmake/android.toolchain.cmake" ]] || missing+=('ndk;27.1.12297006')
[[ -x "$ANDROID_HOME/cmake/3.22.1/bin/cmake" ]] || missing+=('cmake;3.22.1')

# Bootstrap Google's command-line tools on a fresh Linux x86-64 machine.
bootstrap_sdkmanager() (
  set -e
  local dest="$ANDROID_HOME/cmdline-tools/19.0" stage
  mkdir -p "$ANDROID_HOME/cmdline-tools"
  stage=$(mktemp -d "$ANDROID_HOME/.dex-cli.XXXXXXXX")
  trap 'rm -rf -- "$stage"' EXIT
  curl -fsSL --retry 3 -o "$stage/cli.zip" \
    https://dl.google.com/android/repository/commandlinetools-linux-13114758_latest.zip
  echo "7ec965280a073311c339e571cd5de778b9975026cfcbe79f2b1cdcb1e15317ee  $stage/cli.zip" | sha256sum -c -
  unzip -q "$stage/cli.zip" -d "$stage"
  mv -T "$stage/cmdline-tools" "$dest"
)

if (( ${#missing[@]} )); then
  manager="$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager"
  if [[ ! -x "$manager" ]]; then
    manager="$ANDROID_HOME/cmdline-tools/19.0/bin/sdkmanager"
    if [[ ! -x "$manager" ]] && command -v sdkmanager >/dev/null; then
      manager=$(command -v sdkmanager)
    fi
    if [[ ! -x "$manager" ]]; then bootstrap_sdkmanager; fi
  fi
  "$manager" --sdk_root="$ANDROID_HOME" "${missing[@]}"
  if [[ ! -f "$ANDROID_HOME/platforms/android-36/android.jar" || ! -x "$tools/apksigner" ||
        ! -x "$tools/aapt" || ! -f "$ANDROID_NDK_HOME/build/cmake/android.toolchain.cmake" ||
        ! -x "$ANDROID_HOME/cmake/3.22.1/bin/cmake" ]]; then
    echo "Missing Android packages. Review the SDK Manager output and licenses above." >&2
    exit 1
  fi
fi
