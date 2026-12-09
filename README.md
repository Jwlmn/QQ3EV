# QQ3EV · 奇瑞 QQ3 EV 非官方远控客户端

面向 **2026 款全新奇瑞 QQ3 EV** 的 macOS / Android 远控应用，基于
[chery-cloud-sdk](https://github.com/q10283245/chery-cloud-sdk)（MIT）的协议实现。

> ⚠️ 非官方项目，与奇瑞汽车无隶属关系。仅用于**本人拥有或已获授权**的账号和车辆。

---

## 功能

| 模块 | 状态 |
|---|---|
| QQ 短信验证码登录（图片验证码 + 短信） | ✅ 已实机验证 |
| 车辆自动发现 | ✅ 已实机验证 |
| 车况查询（电量/续航/里程/门窗/空调/充电/胎压） | ✅ 已实机验证 |
| 远程控制（锁车/解锁/车窗/空调，共 7 个动作） | ✅ 已实机验证（热爱版 QQ3，2026-12） |
| 预约充电查询与修改 | ✅ 已实机验证 |
| 行驶记录（最近行程 + 日期列表） | ✅ 已实机验证 |
| 状态变化通知（充电/胎压/电量/在线） | ✅ 已实现 |

---

## 界面

奶油白 + QQ 蓝，大圆角呼应车身圆润线条，仅浅色主题。

**底部四个 Tab**：爱车 / 控制 / 状态 / 我的。

**爱车（首页）**纯展示，不承载任何操作入口：

- 官方车型图（1260×480 侧面图）
- **四轮胎压状态**：下方俯视示意图标出四个轮子位置与状态，
  侧边列出每轮状态，点击可高亮
- 电量 / 续航 / 车锁三项概括信息

> 说明：官方只提供一张侧面图，侧视只能看到近侧两个轮子，
> 无法在图上准确标出四个轮子。因此车图作视觉主体，
> 四轮状态用俯视示意图表达。

**二级页面**：

| 页面 | 内容 |
| --- | --- |
| 控制 | 6 个控制动作 + 4 个快捷场景 + 充电预约入口 |
| 状态 | 状态网格 + 里程电量明细 + 充电 + 车辆信息 + 行驶记录入口 |
| 行驶记录 | 最近行程距离/时长、记录开关、有记录的日期列表 |
| 充电预约 | 时段（自绘滚轮）、重复日、总开关；保存后读回校验 |

**胎压限制**：QQ3 只上报 `*TyreLowCall` 告警标志，**没有胎压数值**，
因此只表达「正常 / 告警 / 未知」三态，不编造 bar 值。

设计约束：**只展示 QQ3 实车验证过的功能**。闪灯鸣笛（实测无权限）、
天窗（本车无）、启动车辆（纯电车不适用）等一律不出现在界面上，
避免造出大量禁用按钮。

图标为自绘矢量（Canvas + 圆头粗线），不使用 emoji——emoji 在
macOS / Android 渲染差异大且风格不可控。

## 技术栈

**单一 Kotlin**，macOS 与 Android 共享业务逻辑与 UI：

```
sdk/          纯 JVM 化的 chery-cloud-sdk（无 Android 依赖）
shared/       KMP 共享层
  commonMain/   平台无关：车况模型、控制动作、UI 组件
  jvmCommon/    两端共用：仓库层、主界面
desktop/      macOS 外壳（Compose Desktop）
androidapp/   Android 外壳（Compose + Keystore）
```

- Kotlin 2.2.20 / Compose Multiplatform 1.9.0 / AGP 8.9.2 / Gradle 8.14.3
- macOS 端**不需要 Xcode**

---

## 快速开始

### 环境要求

- JDK 21（`brew install openjdk@21`）
- Android 构建需 Android SDK（`compileSdk 36`）

> macOS 上 Homebrew 的 JDK 不会注册到系统 JVM 目录，直接跑 `./gradlew`
> 会报 `Unable to locate a Java Runtime`。请使用项目自带的 `./gw` 包装器，
> 它会自动探测 JDK。

### 构建与运行

```bash
# macOS：直接运行
./gw :desktop:run

# macOS：打包 .app / .dmg
./gw :desktop:createDistributable
./gw :desktop:packageDmg

# Android：构建 APK
./gw :androidapp:assembleDebug

# 全量构建 + 测试
./gw build
```

产物位置：
- macOS：`desktop/build/compose/binaries/main/app/CheryQQ3.app`
- Android：`androidapp/build/outputs/apk/debug/androidapp-debug.apk`

---

## 关键实现说明

### QQ3 必须走 QQ 专用通道

实测确认，这台车**不在**奇瑞汽车 BFF 的车辆列表（`car-manage/list`）里，
返回 0 辆。必须使用 QQ 专用接口：

| 用途 | 接口 |
|---|---|
| 登录 | `qq-app.mychery.com`（安卓 QQ 1.0.11 协议，`platform=7`） |
| 车辆发现 | `GET /iapp/appUserCar/v2/myCarList` |
| 车况/控制 | NTSP，经 BFF `getTspSdkToken` 换票 |

### 三处必须绕开的坑

1. **权限查询**：`permissions(vin)` 内部依赖 BFF 列表，对 QQ3 必然失败。
   需改用显式 VIN 入口并传 `{vehicleTypeId: 0, authType: [1]}`。
2. **验证码格式**：服务端返回 **data URL**（`data:image/png;base64,...`），
   不是裸 base64，直接解码会报 `Incorrect padding`。
3. **登录必须单进程**：验证码绑定 WAF session cookie，且每次调用都会生成新图。

### 安全设计

- 凭据：macOS 存受限权限文件；Android 用 **AES-GCM + Keystore**
- 高风险动作（解锁、全开车窗）**二次确认**
- 控制指令**绝不自动重发**；超时/不确定保留 seq
- 未知值显示 `—`，不猜测成 0 或"正常"
- 哨兵值处理：`sunroofState=255` 表示无天窗，`65535` 为无效值

### 控制结果语义

```
Success    提交成功且拿到最终成功回执
Pending    已受理，但回执超时（结果未知，勿重复操作）
Failed     明确失败，带服务端原因
Uncertain  网络中断/5xx，结果不确定
```

> `accepted` 只代表受理，不代表车已执行。只有匹配 VIN + seq 的最终回执才算成功。

---

## 已知限制

- **QQ token 无 refreshToken**：过期后需重新走图片验证码 + 短信登录
- 部分动作（寻车、立即充电）实测返回 `A08980 无操作权限`
- **车辆上电/启动状态下指令会被车辆本体拒绝**（回执码 95/31「车辆已启动，
  无法执行」），需熄火锁车后再远程操作；App 会翻译该码并给出提示
- 车辆离线（`online=0`）时指令可能无响应
- 协议可能随服务端更新而变化

---

## 测试

```bash
./gw build    # 89 项测试
```

- `sdk`：72 项（上游合成向量，覆盖加密/签名/回执/边界）
- `shared`：17 项（车况解析、验证码解码、端到端位图渲染）

测试使用合成数据，不登录账号、不发送车辆命令。

---

## 许可

本项目代码遵循 MIT。

**重要**：MIT 仅覆盖本项目独立实现，**不授予**奇瑞接口、数据、商标或原厂软件
的任何权利，也不代表取得奇瑞的商业使用授权。协议实现来自社区 SDK，
具体使用是否符合服务方规则需自行核对。

请勿将本项目用于商业倒卖，勿在 Issue 中公开密码、token、完整 VIN、
设备标识、位置等敏感信息。
