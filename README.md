# Mewi Orbit

Mewi Orbit 是运行在安卓手机上的 AI 智能体外壳。它把对话、文件、终端、内置浏览器和插件式能力放在同一个应用里，并可通过 Shizuku 在用户授权后以 shell 身份访问受限目录。

- 当前版本：0.4.5
- 系统要求：Android 8.0 及以上，arm64 设备
- 包名：`com.youran.mewiorbit`
- 仓库：`youran717/mewi-orbit`

> Mewi Orbit 是独立开发项目，与 DeepSeek 官方无隶属关系。界面与工作方式参考了 DeepSeek Harness 的插件化思路，但不是 DeepSeek Harness 的官方手机版，也不保证与它完全等同。

## 功能

- 多会话保存、改名、搜索和历史恢复；每次打开默认新建会话。
- AI 人设与工作模式：专业、谨慎、快速，可选无视步数限制。
- 对话中显示思考卡、工具卡和命令执行结果；每张思考卡单独显示本次费用，输入栏下方显示会话总费用。
- 人民币计费预选：DeepSeek Flash、DeepSeek V4 Pro、小米 MiMo 等模型可自动填入参考单价，也可手动修改。
- 中断和消息排队；上滑查看旧思考或工具内容时，新内容不再自动拉到最下面，只显示回到底部提示。
- 文件浏览、加入任务上下文、终端命令执行。
- 正式 APK 内置 Python 3.14、pip、Node、npm、npx，可在手机上部署本地程序。
- 内置浏览器，可打开 AstrBot、SkyBOT 等本机网页控制台。
- Shizuku 授权后访问 `Android/data`、`Android/obb`，并以 shell 身份执行终端命令。
- dsh-dafeiyu 大肥鱼本体页面内角色，可拖动并显示智能体状态。
- GitHub 配置同步与检查更新；配置上传不包含 API Key 和 GitHub Token。检查更新默认读官方仓库 `youran717/mewi-orbit` 的 Release，配置同步里填了自定义仓库时优先读自定义仓库且不覆盖已填值；发现新版后手动下载 APK 并自己点安装覆盖，不自动安装。

## 安装

从 GitHub Releases 下载 `mewi-orbit-0.4.5.apk` 后安装。覆盖安装同签名旧版不会清除设置和历史会话。

首次打开会询问是否授权 Shizuku。不授权也能使用对话、普通文件和应用自身身份的终端；受限目录和 shell 身份命令需要先安装并启动 Shizuku，再到「设置 → Shizuku 授权」中允许。

在「设置」里填写自己的模型服务商、接口地址、API Key 和模型后即可开始对话。API Key 和 GitHub Token 只保存在本机，请勿把包含密钥的截图、日志或配置文件发给别人。

## 权限与风险

Mewi Orbit 不是普通聊天应用。授权 Shizuku 后，智能体和终端可能读写受限目录并执行 shell 命令。危险操作审批是应用层保护，不是系统级沙箱，不能替代备份和人工检查。

- 不要在不理解命令含义时批准删除、覆盖、格式化、重启等操作。
- “无视步数限制”可能显著增加 Token 消耗和费用。
- 后台保活和无视电量优化会增加耗电，国产系统仍可能杀后台。
- 内置浏览器允许打开本机 HTTP 控制台；不要把不可信网页当成本地服务使用。
- 计费金额是按填写单价和接口 usage 估算的，实际费用以服务商账单为准。
- 智能体命令靠模型按约定格式输出，不是官方 function calling；模型不守格式时可能只聊天、不执行。

## 从源码构建

Git 仓库只包含 Mewi Orbit 自有源码、少量品牌图片和构建脚本，不直接包含签名钥匙、APK、Node/Python 原生运行时、Shizuku AAR 和大肥鱼动画帧。

先获取可自动下载的第三方依赖：

```bash
./scripts/fetch-deps.sh --shizuku --dafeiyu
```

再准备 JDK 17 和 Android SDK：

```bash
export JAVA_HOME=/path/to/jdk-17
export ANDROID_HOME=/path/to/android-sdk
BUILD_MODE=debug ./build.sh
```

完整 APK 还需要 arm64 Python/Node 运行时包。当前运行时二进制的准确来源与组装清单尚未完全公开记录，因此仅凭 Git 仓库还不能一键复现正式版 0.4.5 APK；详见 [docs/BUILDING.md](docs/BUILDING.md)。设置 `ALLOW_MISSING_RUNTIME=1` 可以只验证 Java/WebView 外壳能否编译，但生成的 APK 不完整。

正式发布包必须使用自己的签名钥匙，并通过环境变量传入。不要把 keystore 或签名口令提交到 Git。

## 当前状态与未真机验证项

0.4.5 已完成本地编译、签名和包内容检查，但以下项目仍需更多真机验证：

- 每张思考卡单独金额、底部总账累加、进入会话和打开历史会话是否停在最底部。
- Shizuku 在不同安卓版本和厂商系统上的授权、shell 命令和 `Android/data` 访问。
- 真实 API 长任务、中断、排队和多会话恢复。
- 后台保活、无视电量优化和开机自启在国产系统上的实际效果。
- Python/pip、Node/npm 部署大型程序时的兼容性。
- 配置同步、检查更新和覆盖升级后的数据保留。
- 大肥鱼拖动、状态气泡和余额显示。

## 第三方致谢

- Shizuku API：RikkaApps，MIT License。
- dsh-dafeiyu：QCYTSN，MIT License；角色素材来自 PC2005-cloud/dsh-pet，MIT License。
- Python：Python Software Foundation，PSF License。
- Node.js、npm、ICU、OpenSSL、SQLite、zlib、c-ares 等运行时组件遵循各自许可证，详见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。

## 许可证

Mewi Orbit 自有代码采用 [MIT License](LICENSE)。Mewi Studio 名称、logo、角色形象和标题图不因代码开源而自动获得商标或形象使用授权；fork 发布时请替换品牌素材。第三方组件遵循各自许可证。
