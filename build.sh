#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$ROOT"

# Build configuration. Override any of these through the environment.
VERSION_CODE="${VERSION_CODE:-115}"
VERSION_NAME="${VERSION_NAME:-0.4.3}"
MIN_SDK="${MIN_SDK:-26}"
TARGET_SDK="${TARGET_SDK:-30}"
ANDROID_PLATFORM="${ANDROID_PLATFORM:-android-30}"
BUILD_MODE="${BUILD_MODE:-unsigned}" # unsigned | debug | release
ALLOW_MISSING_RUNTIME="${ALLOW_MISSING_RUNTIME:-0}"
OUTPUT_APK="${OUTPUT_APK:-$ROOT/out/mewi-orbit-$VERSION_NAME-$BUILD_MODE.apk}"
BUILD_DIR="${BUILD_DIR:-$ROOT/build}"

SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
if [[ -z "$SDK" ]]; then
  echo "错误：请设置 ANDROID_HOME 或 ANDROID_SDK_ROOT 指向 Android SDK。" >&2
  exit 2
fi
if [[ -n "${JAVA_HOME:-}" ]]; then
  export PATH="$JAVA_HOME/bin:$PATH"
fi
for tool in javac keytool python3; do
  command -v "$tool" >/dev/null 2>&1 || { echo "错误：找不到 $tool，请安装 JDK 17 并设置 JAVA_HOME。" >&2; exit 2; }
done

if [[ -z "${BUILD_TOOLS_VERSION:-}" ]]; then
  BUILD_TOOLS_VERSION="$(find "$SDK/build-tools" -mindepth 1 -maxdepth 1 -type d -printf '%f\n' 2>/dev/null | sort -V | tail -n 1)"
fi
BT="$SDK/build-tools/$BUILD_TOOLS_VERSION"
AJ="$SDK/platforms/$ANDROID_PLATFORM/android.jar"
FRAMEWORK_AIDL="$SDK/platforms/$ANDROID_PLATFORM/framework.aidl"
for path in "$BT/aidl" "$BT/d8" "$BT/aapt2" "$BT/zipalign" "$BT/apksigner" "$AJ" "$FRAMEWORK_AIDL"; do
  [[ -e "$path" ]] || { echo "错误：缺少 Android SDK 文件：$path" >&2; exit 2; }
done

missing=()
for jar in libs/api/classes.jar libs/provider/classes.jar libs/aidl/classes.jar libs/shared/classes.jar; do
  [[ -f "$jar" ]] || missing+=("$jar")
done
runtime_missing=()
for path in \
  assets/dafeiyu/lib/client.js \
  assets/dafeiyu/assets/pet-manifest.json \
  assets/python-stdlib.zip \
  assets/npm.zip; do
  [[ -e "$path" ]] || runtime_missing+=("$path")
done
shopt -s nullglob
native_libs=(lib/arm64-v8a/*.so)
pet_frames=(assets/dafeiyu/assets/pet/*.webp)
shopt -u nullglob
(( ${#native_libs[@]} > 0 )) || runtime_missing+=("lib/arm64-v8a/*.so")
(( ${#pet_frames[@]} > 0 )) || runtime_missing+=("assets/dafeiyu/assets/pet/*.webp")

if (( ${#missing[@]} > 0 )); then
  echo "错误：缺少编译依赖：" >&2
  printf '  %s\n' "${missing[@]}" >&2
  echo "先运行 ./scripts/fetch-deps.sh --shizuku" >&2
  exit 3
fi
if (( ${#runtime_missing[@]} > 0 )); then
  if [[ "$ALLOW_MISSING_RUNTIME" == "1" ]]; then
    echo "警告：ALLOW_MISSING_RUNTIME=1，正在构建不完整的 shell-only APK；Python/Node/大肥鱼可能不可用。" >&2
    printf '  缺少 %s\n' "${runtime_missing[@]}" >&2
  else
    echo "错误：缺少完整 APK 所需运行时：" >&2
    printf '  %s\n' "${runtime_missing[@]}" >&2
    echo "运行 ./scripts/fetch-deps.sh --all，并按 docs/BUILDING.md 提供运行时包；仅验证外壳编译可设置 ALLOW_MISSING_RUNTIME=1。" >&2
    exit 3
  fi
fi

rm -rf "$BUILD_DIR"
mkdir -p "$BUILD_DIR/classes" "$BUILD_DIR/dex" "$BUILD_DIR/aidl" "$(dirname "$OUTPUT_APK")"

"$BT/aidl" -I aidl -p "$FRAMEWORK_AIDL" -o "$BUILD_DIR/aidl" \
  aidl/com/youran/mewiorbit/IOrbitShell.aidl

mapfile -t java_sources < <(find src "$BUILD_DIR/aidl" -name '*.java' | sort)
javac -encoding UTF-8 -source 8 -target 8 \
  -cp "$AJ:libs/api/classes.jar:libs/provider/classes.jar:libs/aidl/classes.jar:libs/shared/classes.jar" \
  -d "$BUILD_DIR/classes" "${java_sources[@]}"

mapfile -t class_files < <(find "$BUILD_DIR/classes" -name '*.class' | sort)
"$BT/d8" --lib "$AJ" --min-api "$MIN_SDK" --output "$BUILD_DIR/dex" \
  "${class_files[@]}" \
  libs/api/classes.jar libs/provider/classes.jar libs/aidl/classes.jar libs/shared/classes.jar

"$BT/aapt2" compile --dir res -o "$BUILD_DIR/res.zip"
"$BT/aapt2" link -o "$BUILD_DIR/unsigned.apk" -I "$AJ" \
  --manifest AndroidManifest.xml -A assets "$BUILD_DIR/res.zip" \
  --min-sdk-version "$MIN_SDK" --target-sdk-version "$TARGET_SDK" \
  --version-code "$VERSION_CODE" --version-name "$VERSION_NAME"

python3 - "$BUILD_DIR/unsigned.apk" "$BUILD_DIR/dex/classes.dex" "${native_libs[@]}" <<'PY'
import sys, zipfile
apk, dex, libs = sys.argv[1], sys.argv[2], sys.argv[3:]
with zipfile.ZipFile(apk, "a", compression=zipfile.ZIP_DEFLATED) as z:
    z.write(dex, "classes.dex")
    for lib in libs:
        z.write(lib, lib)
PY

"$BT/zipalign" -f 4 "$BUILD_DIR/unsigned.apk" "$BUILD_DIR/aligned.apk"

case "$BUILD_MODE" in
  unsigned)
    cp "$BUILD_DIR/aligned.apk" "$OUTPUT_APK"
    echo "已生成未签名 APK：$OUTPUT_APK"
    ;;
  debug)
    DEBUG_KEYSTORE="${DEBUG_KEYSTORE:-$BUILD_DIR/debug.keystore}"
    if [[ ! -f "$DEBUG_KEYSTORE" ]]; then
      # Standard Android debug credentials; never use this key for releases.
      keytool -genkeypair -keystore "$DEBUG_KEYSTORE" -alias androiddebugkey \
        -keyalg RSA -keysize 2048 -validity 10000 \
        -storepass android -keypass android \
        -dname "CN=Android Debug,O=Android,C=US" >/dev/null
    fi
    "$BT/apksigner" sign --ks "$DEBUG_KEYSTORE" --ks-pass pass:android \
      --key-pass pass:android --out "$OUTPUT_APK" "$BUILD_DIR/aligned.apk"
    "$BT/apksigner" verify "$OUTPUT_APK"
    echo "已生成 debug 签名 APK：$OUTPUT_APK"
    ;;
  release)
    : "${KEYSTORE_PATH:?错误：release 模式必须设置 KEYSTORE_PATH}"
    : "${KEY_ALIAS:?错误：release 模式必须设置 KEY_ALIAS}"
    : "${KEYSTORE_PASSWORD:?错误：release 模式必须通过环境变量设置 KEYSTORE_PASSWORD}"
    KEY_PASSWORD="${KEY_PASSWORD:-$KEYSTORE_PASSWORD}"
    "$BT/apksigner" sign --ks "$KEYSTORE_PATH" --ks-key-alias "$KEY_ALIAS" \
      --ks-pass "pass:$KEYSTORE_PASSWORD" --key-pass "pass:$KEY_PASSWORD" \
      --out "$OUTPUT_APK" "$BUILD_DIR/aligned.apk"
    "$BT/apksigner" verify "$OUTPUT_APK"
    echo "已生成 release 签名 APK：$OUTPUT_APK"
    ;;
  *)
    echo "错误：BUILD_MODE 只能是 unsigned、debug 或 release。" >&2
    exit 2
    ;;
esac

if command -v sha256sum >/dev/null 2>&1; then
  sha256sum "$OUTPUT_APK"
fi
