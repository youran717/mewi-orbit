#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

DRY_RUN=0
WANT_SHIZUKU=0
WANT_DAFEIYU=0
WANT_RUNTIME=0

usage() {
  cat <<'EOF'
用法：./scripts/fetch-deps.sh [--shizuku] [--dafeiyu] [--runtime] [--all] [--dry-run]

  --shizuku   从 Maven Central 获取 Shizuku API 13.1.5 四个 AAR 并校验 SHA256
  --dafeiyu   从 npm 获取 dsh-dafeiyu 0.1.23，校验后抽取安卓所需子集
  --runtime   按 RUNTIME_BUNDLE_URL 与 RUNTIME_BUNDLE_SHA256 获取运行时包
  --all       获取以上全部依赖
  --dry-run   只显示将要执行的下载，不写文件

不带选项时默认获取 Shizuku。
EOF
}

if (( $# == 0 )); then
  WANT_SHIZUKU=1
fi
while (( $# > 0 )); do
  case "$1" in
    --shizuku) WANT_SHIZUKU=1 ;;
    --dafeiyu) WANT_DAFEIYU=1 ;;
    --runtime) WANT_RUNTIME=1 ;;
    --all) WANT_SHIZUKU=1; WANT_DAFEIYU=1; WANT_RUNTIME=1 ;;
    --dry-run) DRY_RUN=1 ;;
    -h|--help) usage; exit 0 ;;
    *) echo "错误：未知选项 $1" >&2; usage >&2; exit 2 ;;
  esac
  shift
done

need() {
  command -v "$1" >/dev/null 2>&1 || { echo "错误：找不到 $1。" >&2; exit 2; }
}
need curl
need python3
need sha256sum
need unzip

download() {
  local url="$1" out="$2"
  if (( DRY_RUN )); then
    echo "[dry-run] curl -fL $url -o $out"
    return
  fi
  mkdir -p "$(dirname "$out")"
  curl -fL --retry 3 -o "$out.part" "$url"
  mv "$out.part" "$out"
}

verify_sha256() {
  local file="$1" expected="$2"
  if (( DRY_RUN )); then
    echo "[dry-run] sha256sum 校验 $file"
    return
  fi
  echo "$expected  $file" | sha256sum -c -
}

fetch_shizuku() {
  local version="13.1.5"
  local base="https://repo1.maven.org/maven2/dev/rikka/shizuku"
  local -A hashes=(
    [api]="4def9bde498ef8626614c2fc5db9af4749c86f16f6c33e3f5658d35e70bab59b"
    [provider]="b0f18cd9812464ec171c53cac93a819fe411718a3965c311f01eb4de265381b3"
    [aidl]="33fe7191cdd69fcb66d649264f3b0c47acb2f3d6343afc05b98dbbff6f221963"
    [shared]="4659642c9339be0a26e9c65bb8648f7ad6d8f4a465f557993ccbc78802381635"
  )
  local name url aar
  for name in api provider aidl shared; do
    url="$base/$name/$version/$name-$version.aar"
    aar="third_party/downloads/shizuku-$name-$version.aar"
    download "$url" "$aar"
    verify_sha256 "$aar" "${hashes[$name]}"
    if (( DRY_RUN )); then
      echo "[dry-run] 从 $aar 抽取 classes.jar 到 libs/$name/classes.jar"
    else
      mkdir -p "libs/$name"
      unzip -p "$aar" classes.jar > "libs/$name/classes.jar"
      echo "已准备 libs/$name/classes.jar"
    fi
  done
}

fetch_dafeiyu() {
  need tar
  need sha1sum
  local version="0.1.23"
  local url="https://registry.npmjs.org/dsh-dafeiyu/-/dsh-dafeiyu-$version.tgz"
  local expected_sha1="ff0bae26429fe336d288b07aa89fdc09436576ec"
  local tgz="third_party/downloads/dsh-dafeiyu-$version.tgz"
  download "$url" "$tgz"
  if (( DRY_RUN )); then
    echo "[dry-run] sha1sum 校验 $tgz，并抽取 package 子集到 assets/dafeiyu/"
    return
  fi
  echo "$expected_sha1  $tgz" | sha1sum -c -
  rm -rf assets/dafeiyu
  mkdir -p assets/dafeiyu
  # npm 包顶层目录为 package/；只抽取安卓页面内角色实际使用的文件和动画帧。
  tar -xzf "$tgz" -C assets/dafeiyu --strip-components=1 \
    package/LICENSE \
    package/ASSET_LICENSE.md \
    package/cordis.patch.yml \
    package/package.json \
    package/assets/dsh-pet-LICENSE.txt \
    package/assets/pet-manifest.json \
    package/assets/pet \
    package/lib/client.js \
    package/src/balance.js \
    package/src/client-target.js \
    package/src/companion-reducer.js \
    package/src/helper-log.js \
    package/src/helper-process.js \
    package/src/index.js \
    package/src/local-http.js \
    package/src/plugin.js \
    package/src/protocol.js \
    package/src/settings-scope.js \
    package/src/status-copy.js \
    package/src/user-settings.js
  echo "已准备 assets/dafeiyu/（dsh-dafeiyu $version）"
}

fetch_runtime() {
  if [[ -z "${RUNTIME_BUNDLE_URL:-}" || -z "${RUNTIME_BUNDLE_SHA256:-}" ]]; then
    echo "错误：--runtime 需要同时设置 RUNTIME_BUNDLE_URL 和 RUNTIME_BUNDLE_SHA256。" >&2
    echo "当前仓库尚未公布可复现的官方运行时包地址与校验值。" >&2
    exit 3
  fi
  if [[ ! "$RUNTIME_BUNDLE_SHA256" =~ ^[0-9a-fA-F]{64}$ ]]; then
    echo "错误：RUNTIME_BUNDLE_SHA256 必须是 64 位十六进制。" >&2
    exit 2
  fi
  local zip="third_party/downloads/mewi-orbit-runtime-arm64.zip"
  download "$RUNTIME_BUNDLE_URL" "$zip"
  verify_sha256 "$zip" "$RUNTIME_BUNDLE_SHA256"
  if (( DRY_RUN )); then
    echo "[dry-run] 校验并解包运行时到 assets/ 与 lib/"
    return
  fi
  python3 - "$zip" "$ROOT" <<'PY'
import pathlib, sys, zipfile
archive, root = pathlib.Path(sys.argv[1]), pathlib.Path(sys.argv[2]).resolve()
allowed = ("assets/python-stdlib.zip", "assets/npm.zip")
with zipfile.ZipFile(archive) as z:
    for info in z.infolist():
        name = info.filename
        if name.endswith("/"):
            continue
        parts = pathlib.PurePosixPath(name).parts
        if name.startswith("/") or ".." in parts:
            raise SystemExit(f"拒绝不安全路径：{name}")
        if name not in allowed and not (name.startswith("lib/arm64-v8a/") and name.endswith(".so")):
            raise SystemExit(f"拒绝运行时包中的意外文件：{name}")
        target = (root / name).resolve()
        if root not in target.parents:
            raise SystemExit(f"拒绝越界路径：{name}")
        target.parent.mkdir(parents=True, exist_ok=True)
        with z.open(info) as src, open(target, "wb") as dst:
            dst.write(src.read())
print("已准备 Python/Node 运行时文件")
PY
}

(( WANT_SHIZUKU )) && fetch_shizuku
(( WANT_DAFEIYU )) && fetch_dafeiyu
(( WANT_RUNTIME )) && fetch_runtime
