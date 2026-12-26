# 参与贡献

感谢你愿意一起维护 QQ3EV。本文说明从搭环境到提交 PR 的流程，以及本项目特有的约束。

## 项目范围

本项目**只服务 2026 款奇瑞 QQ3 EV**。以下内容不在范围内，请不要为此提 PR：

- 其他奇瑞 / 捷途 / 星途等车型的适配；
- 与 QQ3 远控无关的通用功能。

如果你有范围之外的想法，可以先开 Issue 讨论，由维护者决定是否纳入。

## 搭建环境

- JDK 21 或更高（已在 JDK 27 上验证）
- Android SDK，`compileSdk 37`
- Node.js 仅在修改手环快应用（`bandapp/`）时需要

macOS 下使用项目自带的 `./gw`（会自动定位 JDK）：

```bash
./gw :androidapp:assembleDebug          # 构建 Debug APK
./gw --offline :shared:testDebugUnitTest  # 单元测试
```

Linux / Windows 直接用 Gradle Wrapper，并确保 `JAVA_HOME` 指向 JDK 21+：

```bash
./gradlew :androidapp:assembleDebug     # Windows: gradlew.bat
```

注意：

- `sdk.dir` 写在本机的 `local.properties`（已被忽略），或设置 `ANDROID_HOME`。
- **不要**把本机绝对路径写进 `gradle.properties`、`build.gradle.kts` 等已入库的文件。
- 不要运行 `./gw build`，它包含 `lintDebug`，仓库中历史遗留的 lint 错误会让命令失败。

## 开发流程

1. Fork 仓库，从 `main` 新建分支，命名 `feat/xxx`、`fix/xxx`、`docs/xxx` 等。
2. 完成修改并自测（见下文「测试」）。
3. 向上游的 `main` 提交 Pull Request，按模板填写。
4. CI 自动运行单元测试与 Debug 构建，通过后由维护者审阅合并。

`main` 受分支保护，所有改动必须经 PR 合入，请勿直接推送。

## 提交信息

使用 [Conventional Commits](https://www.conventionalcommits.org/)，描述用中文：

```
<类型>(可选范围): <简短描述>

[可选正文：为什么这样改，而不是改了什么]
```

常用类型：`feat`、`fix`、`refactor`、`perf`、`style`、`docs`、`build`、`test`、`chore`、`revert`。
范围可以是对应模块或功能，例如 `fix(ui): …`、`feat(bandapp): …`、`docs(readme): …`。

示例：

```
fix(ui): 高压休眠时电池温度显示为未知而非上次唤醒的旧值
feat(bandapp): 手环空调支持开启前预设温度
```

## 代码风格

- 遵循 Kotlin 官方代码风格（`kotlin.code.style=official`），4 空格缩进。
- 跟随所在文件的既有写法；注释与文档使用中文。
- 分层约定（详见 README「技术栈」）：
  - `shared/commonMain`：平台无关的模型、动作与 UI 组件；
  - `shared/androidMain`：Android 实现、仓库层、SQLite 与奇瑞接口客户端；
  - `androidapp/`：Android 外壳；
  - `bandapp/`：Vela 快应用。
  - 新增功能时放到对应层级，不要把平台相关代码放进 `commonMain`。
- 保持最小改动，不要顺手做与本次目标无关的重排或重命名。

## 测试

- 修改 `shared` 中的业务逻辑（解析、数据口径、状态机、存储等）时，请新增或更新
  `shared/src/androidUnitTest` 下对应的 Robolectric 单元测试。
- 测试一律使用**合成数据**：不登录真实账号、不发送真实车辆指令、不访问网络。
- 提交前运行 `./gw --offline :shared:testDebugUnitTest` 并确认通过。
- 涉及实车行为（回执码、字段含义、数据口径）的改动，请在 PR 中说明实车验证情况；
  无法实车验证的改动请明确标注「待实车验证」。

## Pull Request 要求

- 一个 PR 只做一件事，范围尽量小；大改动请先开 Issue 讨论。
- 按模板说明：改了什么、为什么、如何验证、是否涉及实车。
- 涉及以下方面的改动，需**同步更新 README 对应章节**：
  - 接口路径、请求参数、协议细节 → 「关键实现说明」
  - 字段含义、哨兵值、统计口径 → 「数据口径约定」
  - 功能状态变化 → 「功能」表格与「已知限制」
  - 手环端变化 → `bandapp/README.md`
- 不要修改 `versionCode` / `versionName`，不要改动签名配置，发布由维护者处理。

## 安全红线

以下内容**绝对不能**提交到仓库，包括 PR、Issue、评论和截图中：

- `secrets.properties`、`local.properties`、任何 `.jks` / `.keystore` / `.p12` / `.pem` 文件；
- `bandapp/sign/` 目录、已签名的 `.rpk`；
- 真实账号的手机号、验证码、控制密码、token、Cookie、会话文件（`*.session`）；
- 完整 VIN、设备标识、位置坐标；
- 未经脱敏的诊断日志原文（「我的 → 诊断日志」导出文件）。

如需用真实数据复现问题，请先用合成数据编写测试，或在 Issue 中描述复现步骤。
不小心提交了敏感信息请立即联系维护者，并视情况更换相应凭据。

## 报告问题

- Bug 请使用「Bug 反馈」模板，尽量附上 App 版本、机型、复现步骤与**脱敏后**的诊断日志。
- 新功能建议请使用「功能建议」模板，并确认属于 QQ3 EV 范围。
- 安全漏洞请**不要**公开提 Issue，见 [SECURITY.md](SECURITY.md)。

## 行为准则

尊重其他参与者，就事论事。本项目是非官方开源项目，维护者会优先处理有明确复现步骤、
范围清晰、附带测试的 Issue 与 PR。
