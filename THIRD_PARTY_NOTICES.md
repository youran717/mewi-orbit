# Third-party notices

Mewi Orbit 自有代码采用 MIT License。正式 APK 和构建过程会使用以下第三方组件；它们不因进入 Mewi Orbit 而改变各自许可证。发布 APK 时应同时保留本文件和各组件随附的许可证文本。

## Shizuku API

- 组件：`dev.rikka.shizuku:api`、`provider`、`aidl`、`shared`
- 版本：13.1.5
- 来源：https://github.com/RikkaApps/Shizuku-API
- 许可证：MIT License
- 说明：Git 仓库不保存 AAR/JAR，`scripts/fetch-deps.sh` 从 Maven Central 下载固定版本并校验 SHA256。

## dsh-dafeiyu 与角色素材

- 组件：dsh-dafeiyu
- 版本：0.1.23
- 作者：QCYTSN
- 来源：https://github.com/QCYTSN/dsh-dafeiyu/
- 代码许可证：MIT License
- 角色素材来源：PC2005-cloud/dsh-pet；当前 whale-tail maid 动画帧按其随附说明为 MIT License。
- 说明：Git 仓库不保存本体代码副本和 3,444 张动画帧，`scripts/fetch-deps.sh` 从 npm 下载固定版本包、校验完整性后抽取安卓页面内角色所需子集。抽取结果保留上游 `LICENSE`、`ASSET_LICENSE.md` 和素材许可证文件。

## Python

- 组件：CPython 3.14.2（Android arm64 正式包内运行时）
- 来源：Python Software Foundation
- 许可证：PSF License
- 说明：Git 仓库不保存 Python 标准库压缩包和原生库。正式包内的许可证文本应随运行时一并保留。

## Node.js 与 npm

- 组件：Node.js 原生运行时、npm 10.9.2、npx
- 来源：Node.js 项目与 npm 项目
- 许可证：Node.js 主要为 MIT License，并包含其他组件许可证；npm 本体为 Artistic License 2.0，npm 依赖遵循各自许可证。
- 说明：Git 仓库不保存 Node 原生库和 npm 压缩包。当前 Node 准确版本、构建来源和校验值仍需在运行时清单中补齐后，才能完整复现正式 APK。

## 其他原生运行时组件

正式 APK 还包含以下组件或其同类库，发布时按各自许可证保留声明：

- ICU：Unicode License。
- OpenSSL：Apache License 2.0。
- SQLite：Public Domain。
- zlib：zlib License。
- c-ares：MIT License。
- libc++：Apache License 2.0 with LLVM Exceptions。

## 品牌与商标

Mewi Studio 名称、logo、六角色形象、标题图和应用图标不按 MIT License 授权。DeepSeek、Xiaomi MiMo、OpenAI、AstrBot、SkyBOT、Shizuku、GitHub 等名称和商标归各自权利人所有；README 中的提及仅用于兼容性说明。
