# QQ3EV · 奇瑞 QQ3 EV 非官方远控客户端

面向 **2026 款奇瑞 QQ3 EV** 的非官方远控项目，核心目标是让手环 / 手表**抬腕即可远控车辆**。
协议实现参考 [chery-cloud-sdk](https://github.com/q10283245/chery-cloud-sdk)（MIT）。

> **项目定位**：穿戴设备是本项目的主要使用入口。由于手环 / 手表不直接联网，奇瑞车云的登录会话
> 与控制密码只能保存在手机端，手机 App 目前仅作为**桥接通道**，负责登录、持有会话、代理车控指令
> 并回传结果，而不是独立的使用目标。

> ⚠️ 非官方项目，与奇瑞汽车无隶属关系。仅用于**本人拥有或已获授权**的账号和车辆。

---

## 功能

| 模块 | 状态 |
|---|---|
| QQ 短信验证码登录（图片验证码 + 短信）、车辆自动发现 | ✅ 已实机验证 |
| 车况查询（电量/续航/里程/门窗/空调/充电/胎压） | ✅ 已实机验证 |
| 远程控制（锁车/解锁/车窗/空调，共 7 个动作；空调开启时长除外） | ✅ 已实机验证 |
| 后备箱 / 前备箱控制（开/关，合并入口） | 🧪 协议已接入，待实车验证 |
| 寻车（鸣笛闪灯，需控制密码） | ✅ 已实机验证 |
| 应用锁（指纹/面容/锁屏密码，切后台立即锁） | ✅ 已真机验证 |
| 电量与预约充电 | ✅ 已实机验证 |
| 行程记录（本地库历史 + 分页加载） | ✅ 已实机验证 |
| 状态变化通知（充电/胎压/电量/在线） | ✅ 已真机验证 |
| 近期指令（本地 SQLite 全量持久化，区分手机 / 穿戴） | ✅ 已真机验证 |
| 手环 / 手表远控（Vela 快应用 + 手机桥接） | ✅ 已真机验证 |

---

## 技术栈

**Kotlin Multiplatform**，业务逻辑与 UI 分层：

```
shared/       KMP 共享层
  commonMain/   平台无关：车况模型、控制动作、UI 组件
  androidMain/  Android 实现：仓库层、主界面、SQLite 本地库
  androidMain/.../api/  内置 QQ3 奇瑞接口客户端（QQ 登录、NTSP 车况/控制/回执）
androidapp/   Android 外壳（Compose + Keystore）
bandapp/      Vela 快应用（手环 / 手表）
```

版本：Kotlin 2.4.21 / Compose Multiplatform 1.11.1 / AGP 9.1.0 / Gradle 9.9.1，
`compileSdk 37`、`minSdk 26`、`targetSdk 36`。

> 版本链被 Haze `2.0.0-alpha04` 锁定（其 AAR 要求 `compileSdk 37` → AGP 9.1+ → Gradle ≥ 9.3.1）。
> AGP 9 内置 Kotlin 与 `kotlin("android")` 冲突，故 `gradle.properties` 中关闭了
> `android.builtInKotlin` 与 `android.newDsl`。升级 Haze 前请确认整条链兼容。

---

## 快速开始

### 环境要求

- JDK 21+（已验证 JDK 27）
- Android SDK（`compileSdk 37`）
- 构建请使用项目自带的 `./gw`（自动探测 JDK）；单测使用 Robolectric 4.18.1。

### 构建与运行

```bash
./gw :androidapp:installDebug      # 构建并安装到已连接设备
./gw :androidapp:assembleDebug     # 只构建 APK
./gw :shared:testDebugUnitTest     # 单元测试
```

产物：`androidapp/build/outputs/apk/debug/androidapp-debug.apk`

### 签名与 SHA1

Release 签名从本地 `secrets.properties` 读取（已被 `.gitignore` 忽略，不要提交）：

```properties
release.keystore.path=/path/to/chery-release.jks
release.keystore.password=<你的 keystore 密码>
release.key.alias=qq3
# key 密码与 keystore 密码相同时可省略
# release.key.password=<你的 key 密码>
```

未配置时 release 构建保持未签名，debug 构建不受影响。查看 SHA1：

```bash
./gw :androidapp:signingReport
```

包名为 `io.github.qq3.android`。更换 keystore 或签名后，需到天地图控制台更新对应 SHA1。

### 地图（天地图）

- WebView 地图用天地图 JS API 4.0（「浏览器端」Key）；地名反查用逆地理编码 + 周边搜索 V2.0
  （「Android平台」Key，绑定包名 + SHA1，两者不能混用）。
- 两个 Key 在 App 内「我的 → 地图」填写，保存在本机 SharedPreferences。
- 同一 Key 有 QPS 限制，请求间隔保持 320ms，429 时冷却 1.5s 重试。
- 坐标约定：领域模型保持 GCJ02，展示与调用逆地理编码前转为 WGS84。

**使用发布 APK 时的 Key 申请信息**：

| APK 类型 | SHA1 | 包名 |
|---|---|---|
| 发布版 | `7F:34:72:CA:15:09:2F:79:84:14:C9:5D:1F:CB:5E:02:C7:64:F5:E2` | `io.github.qq3.android` |
| 开发版（debug） | `B1:CB:38:AA:BE:D8:31:27:DD:5A:F5:F9:06:E4:B3:6B:AD:95:EC:D0` | `io.github.qq3.android` |

自己从源码构建请使用自己的 keystore 生成 SHA1（`./gw :androidapp:signingReport`）。
SHA1 可公开；keystore 与密码不要公开或提交。

---

## 关键实现说明

### QQ3 必须走 QQ 专用通道

该车不在奇瑞 BFF 的车辆列表中，必须使用 QQ 专用接口：

| 用途 | 接口 |
|---|---|
| 登录 | `qq-app.mychery.com`（安卓 QQ 1.0.11 协议，`platform=7`） |
| 车辆发现 | `GET /iapp/appUserCar/v2/myCarList` |
| 车况/控制 | NTSP，经 BFF `getTspSdkToken` 换票 |

### 三处必须绕开的坑

1. **权限查询**：`permissions(vin)` 依赖 BFF 列表，对 QQ3 必然失败；改用显式 VIN 入口并传
   `{vehicleTypeId: 0, authType: [1]}`。
2. **验证码格式**：服务端返回 data URL（`data:image/png;base64,...`），不是裸 base64。
3. **登录必须单进程**：验证码绑定 WAF session cookie，且每次调用都会生成新图。

### 安全设计

- 凭据：AES-GCM + Android Keystore，绝不存明文。
- 应用锁：冷启动与后台返回时验证，优先生物识别、锁屏密码兜底；锁定期间窗口带
  `FLAG_SECURE`，最近任务预览不显示车辆内容。
- 高风险动作（解锁、全开车窗）二次确认；寻车需控制密码，密码只在内存中换 token，
  不落盘、不保存；控制指令绝不自动重发。
- 近期指令只保存动作名、结果、时间、来源（手机 / 穿戴）与失败 / 结果未知时的原因文案，
  不保存 VIN、坐标、控制密码、token 或服务端原始回执；原因与当时弹出的提示一致，
  点击记录上的小图标以气泡查看；退出登录时清空。
- 未知值显示 `—`；哨兵值处理：`sunroofState=255` 表示无天窗，`65535` 为无效值。

### 控制结果语义

```
Success    提交成功且拿到最终成功回执
Pending    已受理，但回执超时（结果未知，勿重复操作）
Failed     明确失败，带服务端原因
Uncertain  网络中断/5xx，结果不确定
```

> `accepted` 只代表受理，不代表车已执行。只有匹配 VIN + seq 的最终回执才算成功。

### 数据口径约定

- 行程：厂商 `/drive/record` 只返回最近 7 天，历史落本机 SQLite（`trip` / `place` 表），
  云端仅作增量来源；进页先读本地再后台同步；分页按天（首屏 7 天，每次 +5 天）。
- 充电枪：`chargingGun` 或 `fastChargingGunState` 任一为已插即判定已插（直流快充只报后者）。
- 功率：取电池端 `totalVoltage × totalCurrent`（`batteryPowerKw`），任何上电状态都有值；
  `instRegenPower` 是桩端口径，未充电恒为 0，不使用。
- 电压/电流：不按充电状态门控，`0.0` 视为无读数；保留区间过滤，`65535` 等哨兵值按未知处理。
- 电池温度：高压休眠时车况接口返回的是上次唤醒的缓存，不是当前值；与电压同源判断，
  电压无读数时温度视为未知。车辆被唤醒（开空调、充电、行驶）后才恢复。
- 胎压：QQ3 只有告警标志、无数值，仅有「正常 / 告警 / 未知」三种状态。
- 空调开启时长：`times` 单位为分钟，固定 5–30 分钟档位；「常开」不传该字段。
  运行中修改时长会带当前温度重新下发（重置倒计时），调温时也会带上当前选择。
- 位置地址：天地图逆地理编码取 `formatted_address`（完整地址）；地址缓存与行程地名缓存
  用不同 key 前缀隔离。
- `rapidCold`/`rapidHeat`、`fastChargingState` 等未验证或不可靠字段不使用。

### 诊断日志

「我的 → 诊断日志」用于排查偶发问题：**先清除日志 → 复现问题 → 导出日志**（系统分享）。

- 记录：接口请求元信息（方法 / 路径 / 状态码 / 耗时 / 错误类别）、车控下发与回执、
  手环桥接事件、关键异常；
- 不记录：token、Cookie、VIN、手机号、验证码、坐标、控制密码、请求/响应原文；
- 仅存本机私有目录 `files/logs/qq3-log.txt`，单文件上限 1 MB，超限自动丢弃旧内容；
- 导出文件带版本 / 设备 / 时间表头，通过 `FileProvider` 交给系统分享面板。

---

## 手环 / 手表远控

这是项目的核心功能，手机 App 作为它的桥接通道。

`bandapp/` 是 Vela 快应用（`.rpk`），通过小米 `@system.interconnect` 与手机端桥接服务通信；
设备不直接联网，车云会话与控制密码都留在手机端。支持电量/续航、车锁、车窗三档、寻车、
空调开关与温度，并按圆屏 / 矩形 / 胶囊屏自适应。界面与 App 一致采用 light 主题、
车图 Hero 与可纵向滑动的单页首页（电量与空调控制直接内联在首页）。

- 手机端入口：「我的 → 手环 / 手表远控」；需开启前台保活服务。常驻通知的标题 / 正文
  可在「我的 → 通知文案」自定义（标题 ≤ 24 字、正文 ≤ 48 字，留空恢复默认）。
- 包名与手机 App 一致（`io.github.qq3.android`），且两端签名一致；个人调试用 debug keystore。
- 安装与调试见 [bandapp/README.md](bandapp/README.md)。
- 开启应用锁时，手环请求需先在手机上解锁；控制密码仅加密缓存在手机端。
- 车控采用两段回执：手机受理后立即回「已下发，等待车端确认」，后台拿到车端最终结果后再补发成功/失败，避免同步等待 30 秒。
- 穿戴端下发的指令同样写入手机端指令历史，来源标记为「穿戴」；两段回执拿到最终结果后回填该条记录。

---

## 已知限制

- **QQ token 无 refreshToken**，过期后需重新走图片验证码 + 短信登录。
- **手机界面寻车每次都要输入控制密码**（手环/手表可选择加密缓存）。凭证流程：
  取 RSA 公钥（`channelCode:"chery"`）→ 加密 PIN → `/asd/v1/password/valid` 换 `jtwToken`
  → 放入 `x-Rc-Pwd` 发车控。`x-Rc-Pwd` 放的是 token 而非密码；`find_car` 的 `controlType`
  固定为 1；失败不自动重试。
- **充电启停不可用**：服务端对充电启停单独返回 `A08980 无操作权限`，界面不提供入口；
  预约充电正常。
- **后备箱 / 前备箱未实机验证**：按上游控制目录接入 NTSP 路径（尾门
  `/asc/v1/vc/tailgateControl`、电动前备箱 `/asc/v1/vc/powered/frunk`），先不带控制
  密码直接下发；若实车返回 `A08980`，需改为控制密码流程或改用
  `/asc/v1/vc/frontTrunkControl`。
- **车辆上电/启动状态下指令会被车辆本体拒绝**（回执码 95/31），需熄火锁车后再操作。
- 车辆离线（`online=0`）时指令可能无响应；协议可能随服务端更新而变化。

---

## 测试

```bash
./gw --offline :shared:testDebugUnitTest
```

测试使用合成数据，不登录账号、不发送车辆命令。不要用 `./gw build` 跑测试：它包含
`lintDebug`，仓库中历史遗留的 7 个 lint 错误会让命令失败。

---

## 参与贡献

本项目只服务 2026 款奇瑞 QQ3 EV，欢迎提交 PR。开发环境、提交流程、提交信息规范、
测试要求与安全红线见 [CONTRIBUTING.md](.github/CONTRIBUTING.md)。

- 报告问题 / 提建议请使用 [Issue 模板](https://github.com/Jwlmn/QQ3EV/issues/new/choose)，
  附上 App 版本、机型、复现步骤与**脱敏后**的诊断日志；
- 安全漏洞请勿公开提 Issue，见 [SECURITY.md](.github/SECURITY.md)；
- 发布 APK 仅由维护者签名发布，贡献者不需要也不应接触发布密钥。

---

## 许可

本项目代码遵循 MIT。

**重要**：MIT 仅覆盖本项目独立实现，**不授予**奇瑞接口、数据、商标或原厂软件的任何权利，
也不代表取得奇瑞的商业使用授权。协议实现来自社区 SDK，使用是否符合服务方规则需自行核对。

请勿用于商业倒卖；勿在 Issue 中公开密码、token、完整 VIN、设备标识、位置等敏感信息。
