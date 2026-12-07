#!/usr/bin/env bash
# Build the APK inside Docker, so this computer needs nothing but Docker.
# Usage: ./build.sh [gradle task ...]        (default: testReleaseUnitTest assembleRelease)
# The APK lands in app/build/outputs/apk/release/app-release.apk.
# GRADLE_VOLUME names the Docker volume that keeps Gradle's cache and your debug signing key between builds:
# keep it the same, or the next install over the app on the TV fails with INSTALL_FAILED_UPDATE_INCOMPATIBLE.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")" && pwd)"
IMAGE="${IMAGE:-pixel-seasons-build}"
GRADLE_VOLUME="${GRADLE_VOLUME:-pixel-seasons-gradle}"
# SIGNING_DIR: a folder with keystore.properties and the keystore it names, for a release-signed APK.
SIGNING_ARGS=()
if [ -n "${SIGNING_DIR:-}" ]; then
  [ -f "$SIGNING_DIR/keystore.properties" ] || { echo "ERROR: no keystore.properties in $SIGNING_DIR" >&2; exit 1; }
  SIGNING_ARGS=(-v "$SIGNING_DIR:/signing:ro" -e SEASONS_SIGNING=/signing/keystore.properties)
fi
TASKS=("$@")
[ ${#TASKS[@]} -gt 0 ] || TASKS=(testReleaseUnitTest assembleRelease)
command -v docker >/dev/null || { echo "ERROR: docker is not installed." >&2; exit 1; }
# x86-64 even on ARM: the AAPT2 the Android Gradle plugin downloads exists for x86-64 only.
PLATFORM=linux/amd64
if ! docker image inspect "$IMAGE" >/dev/null 2>&1; then
  echo "Building the $IMAGE image once (JDK 17, Android SDK 34; a few minutes)..."
  docker build --platform "$PLATFORM" -t "$IMAGE" "$ROOT/docker"
fi
docker run --rm --platform "$PLATFORM" --user "$(id -u):$(id -g)" \
  -v "$ROOT:/src" -v "$GRADLE_VOLUME:/gradle" -w /src ${SIGNING_ARGS[@]+"${SIGNING_ARGS[@]}"} \
  "$IMAGE" sh ./gradlew --no-daemon --console=plain "${TASKS[@]}"
apk="$ROOT/app/build/outputs/apk/release/app-release.apk"
[ -f "$apk" ] && echo "APK: ${apk#"$ROOT"/} ($(wc -c < "$apk" | tr -d ' ') bytes)"
