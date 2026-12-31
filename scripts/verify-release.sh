#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

fail=0
required=(
  README.md LICENSE THIRD_PARTY_NOTICES.md SECURITY.md .gitignore
  AndroidManifest.xml build.sh docs/BUILDING.md
  scripts/fetch-deps.sh scripts/verify-release.sh
  aidl/com/youran/mewiorbit/IOrbitShell.aidl
  assets/index.html assets/logo.webp assets/title-bg.webp
  assets/about-hero.webp assets/studio.webp
)
for path in "${required[@]}"; do
  if [[ ! -f "$path" ]]; then
    echo "缺少必需文件：$path" >&2
    fail=1
  fi
done

# 只检查拟提交的源码树；下载依赖和构建产物应被 .gitignore 忽略。
forbidden="$(find . \
  \( -path './build' -o -path './out' -o -path './libs' -o -path './lib' \
     -o -path './third_party' -o -path './assets/dafeiyu' -o -path './.git' \) -prune -o \
  -type f \( -iname '*.keystore' -o -iname '*.jks' -o -iname '*.p12' \
     -o -iname '*.apk' -o -iname '*.aab' -o -iname '*.dex' -o -iname '*.class' \
     -o -iname '*.so' -o -iname '*.aar' -o -iname '*.jar' \
     -o -iname '*.zip' -o -iname '*.tgz' -o -iname '*.tar.gz' \) -print)"
if [[ -n "$forbidden" ]]; then
  echo "发现不应提交的二进制或密钥文件：" >&2
  echo "$forbidden" >&2
  fail=1
fi

python3 - <<'PY'
import pathlib, re, sys
root = pathlib.Path.cwd()
skip_dirs = {"build", "out", "libs", "lib", "third_party", ".git"}
skip_paths = {root / "assets" / "dafeiyu"}
patterns = [
    ("GitHub Token", re.compile(r"\b(?:ghp|gho|ghu|ghs|ghr)_[A-Za-z0-9]{20,}\b")),
    ("GitHub fine-grained Token", re.compile(r"\bgithub_pat_[A-Za-z0-9_]{20,}\b")),
    ("API Key", re.compile(r"\bsk-[A-Za-z0-9_-]{20,}\b")),
    ("私钥", re.compile(r"-----BEGIN (?:RSA |EC |OPENSSH )?PRIVATE KEY-----")),
    ("本机绝对路径", re.compile(r"(?:/ho" + r"me/[^/\s]+/|~/" + r"work" + r"space/)")),
]
failed = False
for path in root.rglob("*"):
    if not path.is_file():
        continue
    if any(part in skip_dirs for part in path.relative_to(root).parts):
        continue
    if any(str(path).startswith(str(p)) for p in skip_paths):
        continue
    if path.suffix.lower() in {".png", ".webp", ".jpg", ".jpeg", ".gif"}:
        continue
    text = path.read_text(encoding="utf-8", errors="ignore")
    for label, pattern in patterns:
        if pattern.search(text):
            print(f"发现疑似{label}：{path.relative_to(root)}", file=sys.stderr)
            failed = True
index = (root / "assets/index.html").read_text(encoding="utf-8")
checks = [
    ("配置上传必须使用 collectConfig(false)", "JSON.stringify(collectConfig(false)" in index),
    ("默认更新仓库必须是 youran717/mewi-orbit", 'DEFAULT_UPDATE_REPO={owner:"youran717",repo:"mewi-orbit"}' in index),
    ("检查更新不得发送 GitHub Token", 'releases/latest",{headers:{"Accept":"application/vnd.github+json"}}' in index),
]
for label, ok in checks:
    if not ok:
        print(f"检查失败：{label}", file=sys.stderr)
        failed = True
sys.exit(1 if failed else 0)
PY

if (( $# > 0 )); then
  apk="$1"
  [[ -f "$apk" ]] || { echo "找不到 APK：$apk" >&2; exit 2; }
  sha256sum "$apk"
  if [[ -n "${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}" ]]; then
    sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
    bt="$(find "$sdk/build-tools" -mindepth 1 -maxdepth 1 -type d | sort -V | tail -n 1)"
    "$bt/apksigner" verify "$apk"
    "$bt/aapt" dump badging "$apk" | head -n 5
  fi
fi

if (( fail )); then
  exit 1
fi
echo "发布前检查通过：未发现被禁文件或常见密钥格式。"
