# 构建 Mewi Orbit

Mewi Orbit 当前不使用 Gradle，而是用 `build.sh` 调用 Android SDK 的 `aidl`、`javac`、`d8`、`aapt2`、`zipalign` 和 `apksigner`。

## 环境

- JDK 17
- Android SDK，包含 `platforms/android-30` 和一套 build-tools
- Bash、Python 3、curl、tar、unzip、sha256sum、sha1sum

设置环境变量：

```bash
export JAVA_HOME=/path/to/jdk-17
export ANDROID_HOME=/path/to/android-sdk
```

可选变量：

| 变量 | 默认值 | 说明 |
|---|---|---|
| `BUILD_TOOLS_VERSION` | SDK 中最高版本 | 指定 build-tools 版本 |
| `ANDROID_PLATFORM` | `android-30` | 编译平台目录 |
| `VERSION_CODE` | `114` | APK 内部版本号 |
| `VERSION_NAME` | `0.4.2` | APK 显示版本号 |
| `MIN_SDK` | `26` | 最低安卓版本 |
| `TARGET_SDK` | `30` | 目标安卓版本 |
| `BUILD_MODE` | `unsigned` | `unsigned`、`debug` 或 `release` |
| `OUTPUT_APK` | `out/mewi-orbit-<版本>-<模式>.apk` | 输出路径 |
| `ALLOW_MISSING_RUNTIME` | `0` | 设为 `1` 时只验证外壳编译，APK 不完整 |

## 获取依赖

获取 Shizuku 和大肥鱼固定版本：

```bash
./scripts/fetch-deps.sh --shizuku --dafeiyu
```

脚本会校验下载文件哈希，并把结果放进被 `.gitignore` 忽略的 `libs/` 与 `assets/dafeiyu/`。大肥鱼 npm 包体积较大，下载和解包需要预留足够空间与时间。

完整 APK 还需要以下运行时文件：

```text
assets/python-stdlib.zip
assets/npm.zip
lib/arm64-v8a/*.so
```

这些文件不进 Git。维护者提供运行时包时，可通过环境变量让脚本下载并强制校验：

```bash
export RUNTIME_BUNDLE_URL="https://example.invalid/mewi-orbit-runtime-arm64.zip"
export RUNTIME_BUNDLE_SHA256="<64 位十六进制 SHA256>"
./scripts/fetch-deps.sh --runtime
```

运行时包内部应直接包含 `assets/` 和 `lib/` 两棵目录。脚本会拒绝绝对路径和 `..` 路径条目。

当前公开源码仍缺少 Node 准确版本、每个原生库来源与校验值、`liborbitpython.so` 启动器源码或生成脚本。因此，现阶段不能只靠 Git 仓库一键完整复现正式版 0.4.2 APK。补齐运行时清单前，README 和 Release 说明必须如实保留这一限制。

## 构建模式

未签名包：

```bash
BUILD_MODE=unsigned ./build.sh
```

debug 签名包：

```bash
BUILD_MODE=debug ./build.sh
```

只验证 Java/WebView 外壳：

```bash
ALLOW_MISSING_RUNTIME=1 BUILD_MODE=debug ./build.sh
```

这种包缺少 Python、Node 或大肥鱼运行时，不能当正式版发布。

release 签名包：

```bash
export KEYSTORE_PATH=/path/to/release.keystore
export KEY_ALIAS=your-alias
export KEYSTORE_PASSWORD='通过安全环境注入，不要写进脚本'
export KEY_PASSWORD='可省略，默认与 KEYSTORE_PASSWORD 相同'
BUILD_MODE=release ./build.sh
```

不要把 keystore、口令或 `.env` 文件提交到 Git。

## 检查更新

公开源码默认从 `youran717/mewi-orbit` 的 GitHub Releases 检查更新。用户在配置同步中填了自定义仓库时，检查更新改读该仓库，且不会覆盖已填值；清空自定义仓库后恢复默认仓库。启动自动检查开关默认开启，可在关于页关闭。

已经安装的旧 APK 不会因为源码仓库改动而自动获得新逻辑；默认更新源改动需要随新版 APK 一起发布，用户安装新版后才生效。

## 发布前检查

```bash
./scripts/verify-release.sh
./scripts/verify-release.sh out/mewi-orbit-0.4.2-release.apk
```

检查脚本会拦截仓库中的 keystore、APK、dex、class、so、AAR、JAR、压缩包和大肥鱼动画帧，并扫描常见密钥格式与本机绝对路径。
