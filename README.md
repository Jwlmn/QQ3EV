# QQ3EV · 奇瑞 QQ3 EV 非官方远控客户端

面向 **2026 款奇瑞 QQ3 EV** 的 Android 远控应用，协议实现参考
[chery-cloud-sdk](https://github.com/q10283245/chery-cloud-sdk)（MIT）。

> ⚠️ 非官方项目，与奇瑞汽车无隶属关系。仅用于**本人拥有或已获授权**的账号和车辆。

---

## 功能

| 模块 | 状态 |
|---|---|
| QQ 短信验证码登录（图片验证码 + 短信）、车辆自动发现 | ✅ 已实机验证 |
| 车况查询（电量/续航/里程/门窗/空调/充电/胎压） | ✅ 已实机验证 |
| 远程控制（锁车/解锁/车窗/空调，共 7 个动作） | ✅ 已实机验证 |
| 后备箱 / 前备箱控制（开/关，合并入口） | 🧪 协议已接入，待实车验证 |
| 寻车（鸣笛闪灯，需控制密码） | ✅ 已实机验证 |
| 应用锁（指纹/面容/锁屏密码，切后台立即锁） | ✅ 已实现 |
| 电量与预约充电 | ✅ 已实机验证 |
| 行程记录（本地库历史 + 分页加载） | ✅ 已实机验证 |
| 状态变化通知（充电/胎压/电量/在线） | ✅ 已实现 |
| 近期指令（本地 SQLite 全量持久化，区分手机 / 穿戴） | ✅ 已实现 |
| 手环 / 手表远控（Vela 快应用 + 手机桥接） | 🧪 待真机验证 |

---

## 界面

浅灰画布 + 纯白/玻璃卡片 + 近黑文字，点缀色只用蓝，仅浅色主题。顶部使用淡蓝→暖光的
Hero 渐变托住车图与玻璃卡片；层次靠 1dp 描边而非投影；主操作按钮用蓝/近黑。底部导航、
浮层与卡片使用 [Haze](https://github.com/chrisbanes/haze) 液态玻璃材质；长列表按天分组，
避免每一项都做玻璃合成。

- **边到边**：玻璃背景铺满至屏幕底部，内容用 `navigationBarsPadding()` 避开小白条。
- **刷新**：统一使用下拉刷新，页面顶部不设刷新按钮；当前位置页在地图外的区域下拉刷新，
  地图区域保留原生拖动/缩放手势。
- **三个 Tab**：爱车 / 空调 / 我的，支持左右滑动切换；行程、充电与续航、
  当前位置是二级页。二级页仍保留底部导航，系统返回回到所属 Tab 的根页。
- **爱车**：Hero 车图 + 充电与续航摘要（状态/电量与同行续航、CLTC/电量条/电池温度、电压、电流、功率四列同行）+
  四宫格快捷操作（上锁/解锁、车窗、前/后备箱、寻车）+ 座舱环境/当前位置紧凑卡 + 胎压监测 +
  行程入口。当前位置卡不加载真实地图，只显示在线状态、地址、导航箭头和淡地图纹理；
  点击进入当前位置二级页。页面可滚动，下拉刷新车况。
- **空调**：大号目标温度 + 开关 + 15–31℃ 双向绑定步进器（两端显示 LO/HI，不可手输）+
  开启时长（常开 / 5 / 10 / 15 / 20 / 30 分钟，点击弹出滚轮选择，对应 `times`，默认常开）；
  保留 App 层的 600ms 防抖、待确认意图值与失败回滚。不提供模式、风量。
- **充电与续航（二级）**：电量明细（电量百分比与综合续航、CLTC 同行）+ 预约充电
  （总开关、周一至周日重复日、开始/结束时间同行展示、点击弹出小时/分钟滚轮并
  滚动自动选中、时长）。立即充电启停被服务端拒绝，界面不提供入口。
- **前/后备箱**：首页合并为一个入口，点击后滚轮选择后备箱或前备箱的开启/关闭；
  后备箱车况无开闭状态，前备箱按 `hood` 显示当前状态。
- **当前位置（二级）**：真实天地图、地址/坐标、距我距离、导航到车、闪灯鸣笛（需控制密码）、
  刷新定位；无地图 Key 时提供去配置入口。
- **行程（二级）**：行程列表（本地库分页 + 记录开关）与单次轨迹。
- **我的**：当前车辆、车身状态（30 秒轮询 + 下拉刷新）、近期指令（卡片展示最近 3 条，
  点击进入完整列表；本地 SQLite 全量持久化，区分手机 / 穿戴来源，可清除）、应用锁、
  手环/手表远控、控制密码、地图密钥、本地缓存、检查更新、退出。
- **弹窗**：车锁/车窗二次确认、车窗三档滚轮选择、前/后备箱滚轮选择、寻车控制密码、
  地图密钥、手环密码、更新等。
- **图标**为自绘矢量，不使用 emoji；字号收敛为 10 档（新增 Hero 40sp），Material 文字
  同样映射进该阶梯。

### 数据与显示约定

- 行程：厂商 `/drive/record` 只返回最近 7 天，历史落本机 SQLite（`trip` / `place` 表），
  云端仅作增量来源；进页先读本地再后台同步；分页按天（首屏 7 天，每次 +5 天）。
- 充电枪：`chargingGun` 或 `fastChargingGunState` 任一为已插即判定已插（直流快充只报后者）。
- 功率：界面用电池端 `totalVoltage × totalCurrent`（`batteryPowerKw`），任何上电状态都有值；
  `instRegenPower` 是桩端口径，未充电恒为 0，界面已不使用。符号按习惯显示为耗电负、充电正。
- 电压/电流：不按充电状态门控，但 `0.0` 视为无读数显示「—」；保留区间过滤，`65535` 等哨兵值
  按未知处理。
- 胎压：QQ3 只有告警标志、无数值，仅显示「正常 / 告警 / 未知」。
- 空调开启时长：`times` 单位为分钟，固定 5–30 分钟档位；「常开」不传该字段。
  运行中修改时长会带当前温度重新下发（重置倒计时），调温时也会带上当前选择。
- 位置地址：紧凑卡使用天地图逆地理编码的 `formatted_address`（完整地址），失败或无 Key
  时回退显示 5 位小数坐标；地址缓存与行程地名缓存用不同 key 前缀隔离。
- 只展示实车验证过的功能（前/后备箱控制、空调开启时长 `times` 为未实机验证的例外，
  界面已提示）；`rapidCold`/`rapidHeat`、`fastChargingState` 等未验证或不可靠字段不在界面使用。
- 近期指令只保存动作名、结果、时间与来源（手机 / 穿戴），不保存 VIN、坐标、控制密码、
  token 或服务端原始错误文本；退出登录时清空。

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
release.keystore.path=/Users/liwenlu/chery-release.jks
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
- 未知值显示 `—`；哨兵值处理：`sunroofState=255` 表示无天窗，`65535` 为无效值。

### 控制结果语义

```
Success    提交成功且拿到最终成功回执
Pending    已受理，但回执超时（结果未知，勿重复操作）
Failed     明确失败，带服务端原因
Uncertain  网络中断/5xx，结果不确定
```

> `accepted` 只代表受理，不代表车已执行。只有匹配 VIN + seq 的最终回执才算成功。

---

## 手环 / 手表远控

`bandapp/` 是 Vela 快应用（`.rpk`），通过小米 `@system.interconnect` 与手机端桥接服务通信；
设备不直接联网，车云会话与控制密码都留在手机端。支持电量/续航、车锁、车窗三档、寻车、
空调开关与温度，并按圆屏 / 矩形 / 胶囊屏自适应。界面与 App 一致采用 light 主题、
车图 Hero 与可纵向滑动的单页首页（电量与空调控制直接内联在首页）。

- 手机端入口：「我的 → 手环 / 手表远控」；需开启前台保活服务。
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

## 许可

本项目代码遵循 MIT。

**重要**：MIT 仅覆盖本项目独立实现，**不授予**奇瑞接口、数据、商标或原厂软件的任何权利，
也不代表取得奇瑞的商业使用授权。协议实现来自社区 SDK，使用是否符合服务方规则需自行核对。

请勿用于商业倒卖；勿在 Issue 中公开密码、token、完整 VIN、设备标识、位置等敏感信息。
