#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
: "${VERSION:?Pass the candidate or release version; this script does not upload or tag}"
[[ $# == 0 ]] || { echo "Unexpected arguments" >&2; exit 2; }
export GROUP=com.github.gycrosskit.in-app-message
export ANDROID_HOME="${ANDROID_HOME:-$HOME/Library/Android/sdk}"
# staging 为本脚本独占的生成仓库，不能把旧版本混入候选归档。
rm -rf build/maven
bash gradlew --init-script "$PWD/scripts/ci-repositories.gradle" --no-daemon --max-workers=1 -Dorg.gradle.parallel=false :in-app-message:publishAllPublicationsToStagingRepository
python3 scripts/jitpack-metadata.py build/maven/com/github/gycrosskit/in-app-message
python3 scripts/check-maven.py build/maven com.github.gycrosskit.in-app-message "$VERSION" in-app-message ios_arm64,ios_x64,ios_simulator_arm64,ohos_arm64 in-app-message,in-app-message-android,in-app-message-iosarm64,in-app-message-iosx64,in-app-message-iossimulatorarm64,in-app-message-ohosarm64 --max-jvm-major 55
mkdir -p build/prebuilt
COPYFILE_DISABLE=1 tar --no-xattrs -czf build/prebuilt/in-app-message-maven.tar.gz -C build/maven com/github/gycrosskit/in-app-message
(cd build/prebuilt && shasum -a 256 in-app-message-maven.tar.gz > in-app-message-maven.tar.gz.sha256)
