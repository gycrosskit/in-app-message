#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
export VERSION=0.1.0 GROUP=com.github.gycrosskit.in-app-message
export ANDROID_HOME="${ANDROID_HOME:-$HOME/Library/Android/sdk}"
if [[ -n "${HARMONY_CLT_HOME:-}" ]]; then export DEVECO_SDK_HOME="$HARMONY_CLT_HOME/sdk"; fi
gradle=(bash gradlew --no-daemon --max-workers=2)
# 仅使用本项目的本地 Maven 目录，防止误消费远端或旧制品。
"${gradle[@]}" :in-app-message:testDebugUnitTest
bash scripts/build.sh package --platform maven
"${gradle[@]}" -p verification-consumer verifyIsolation assembleDebug compileKotlinIosArm64 \
  compileKotlinIosX64 linkDebugFrameworkIosSimulatorArm64 compileKotlinOhosArm64
python3 - <<'PY'
from pathlib import Path
import xml.etree.ElementTree as ET
from zipfile import ZipFile

tests = list(Path("in-app-message/build/test-results/testDebugUnitTest").glob("TEST-*.xml"))
executed = sum(int(s.get("tests")) - int(s.get("skipped")) for s in (ET.parse(f).getroot() for f in tests))
assert executed > 0, "No unit tests ran"
out = Path("verification-consumer/build")
manifest, = (out / "intermediates/merged_manifests/debug").glob("*/AndroidManifest.xml")
assert not any(s in manifest.read_text() for s in ("POST_NOTIFICATIONS", "cn.jpush", "cn.jiguang"))
apk, = (out / "outputs/apk/debug").glob("*.apk")
with ZipFile(apk) as package:
    assert not any("jpush" in p.lower() or "jcore" in p.lower() for p in package.namelist())
print(f"PASS {executed} tests, independent APK and manifest checked")
PY
