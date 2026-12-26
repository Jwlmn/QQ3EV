# QQ3 远控 · 手环 / 手表（个人调试版）

适配不同手环 / 手表的 Vela 快应用，通过小米 `@system.interconnect` 与手机端
QQ3 Android App 通信。设备不直接联网，也不保存车云会话或控制密码。

> 当前状态：Android debug APK 与 rpk 均已编译通过；尚未在多设备真机上
> 验证安装、interconnect 授权与实车车控，首次联调请按下方步骤逐项确认。

## 多设备适配

界面以 336px 为设计基准宽度，`px` 会按屏幕实际宽度等比缩放；纵向布局
使用弹性伸缩，并根据 `@system.device` 返回的屏幕形状 / 宽高比切换紧凑
布局（圆屏手表、小尺寸矩形手表）与常规布局（矩形手环），胶囊形手环
使用同一套弹性布局自动铺满高屏。当前适配的设备类型包括小米手环
8 Pro / 9 / 9 Pro / 10、Xiaomi Watch S1 Pro / H1 / S3 / S4 / S5 系列、
REDMI Watch 4 / 5 等 Vela 设备（以实际固件支持为准）。

界面采用与手机 App 一致的 **light 主题**：浅灰画布、纯白卡片、发丝描边、
近黑文字、蓝色点缀，顶部使用淡蓝→暖光的 Hero 渐变。首页为单页纵向布局，
从上到下依次是车名/在线状态与车图、充电与续航完整卡（电量、综合续航、
电量条、温度/电压/电流/功率）、**车锁（已上锁/已解锁）、车窗（已关窗/已开窗/
已留缝）、寻车** 三张快捷卡、空调控制卡（状态、目标温度、步进按钮与开关）
以及底部连接状态。

首页允许超过一屏，使用 Vela `scroll` 纵向滑动查看完整内容；圆屏与胶囊屏
分别保留上下安全边距。电量与空调不再设置二级页面；车锁、车窗与寻车仍使用
轻量二次确认弹窗 / 车窗档位滚轮，弹窗同样使用浅色样式。

## 架构

```text
手环快应用（.rpk，本目录）
  │ interconnect（BLE，JSON，超过 100 字符自动分片）
  ▼
手机 App（io.github.qq3.android）
  │ 小米穿戴 SDK 1.4 + 前台服务
  ▼
QQ3Repository → 奇瑞云 → 车辆
```

手机端只暴露白名单请求：

- `ping`
- `snapshot`：车辆电量、续航、车锁、车窗、空调、在线/充电状态
- `cmd`：`lock` / `unlock` / `window_close` / `window_vent` /
  `window_open` / `find_car` / `air_on` / `air_off` / `air_temp`

## 前提：包名与签名必须一致

快应用 `manifest.json` 的 `package` 必须等于 Android App 的 `applicationId`，
当前两者都是 `io.github.qq3.android`。同时两端必须使用同一套签名：

- 手环 rpk 的 `sign/debug/private.pem`、`certificate.pem` 要来自
  **构建手机 debug APK 所用的 debug keystore**；
- release 版本同理，必须使用 release keystore。

`bandapp/sign/` 已在 `.gitignore` 中，私钥不会入库。首次使用可运行：

```bash
./tools/extract-debug-sign.sh
```

脚本会从 `~/.android/debug.keystore` 提取 debug 证书与私钥。

## 构建手环 rpk

```bash
cd bandapp
npm install
npm run build
```

产物在 `bandapp/dist/io.github.qq3.android.debug.0.3.2.rpk`。也可以在 AIoT-IDE 中打开 `bandapp`
选择 watch 模拟器调试 UI；模拟器与手机互联需要外接蓝牙适配器，联调建议真机。

> `package.json` 里用 `overrides` 把 `stdout-update` 固定到 `4.0.1`：
> `4.1.1` 的包目录是 `dist/` 但 `exports` 仍指向 `lib/`，会导致 `aiot build` 启动时报模块缺失。
>
> 首页滚动使用 API Level 2 的 `scroll` 组件，`manifest.json` 的 `minAPILevel`
> 已提升到 2；仅支持 API Level 2 及以上的设备可安装。当前 `npm run build`
> 使用 `sign/debug` 签名；需要 release 包时使用 `npm run release`（`sign/release`）。

## 手机端准备

1. 构建并安装 debug APK：`./gw :androidapp:assembleDebug`。
2. 打开 App →「我的」→「手环 / 手表远控」，开启开关。
3. 在「控制密码」里设置寻车用的控制密码（使用 Android Keystore 加密保存）。
4. 允许通知权限；手机需安装并登录「小米运动健康」，且已连接手环。
5. 保持前台服务运行（通知栏默认显示「穿戴设备远控已开启」，文案可在手机端「我的 → 通知文案」自定义）。

> 应用锁开启且手机 App 处于锁定态时，桥接层会拒绝设备请求，需要先在手机上解锁。
> 退出登录会自动关闭手环 / 手表远控并清除控制密码缓存。

## 安装到设备

使用 AstroBox（非官方工具）安装 `dist/*.rpk`：

1. 手机与手环 / 手表通过小米运动健康保持连接；
2. AstroBox 连接设备，选择快应用/rpk 安装；
3. 若之前装过同包名旧包，先卸载再安装，确保签名替换干净。

安装后打开设备上的「QQ3 远控」，首次会向手机请求 `DEVICE_MANAGER` 权限；
在手机端确认授权。若连接一直显示「手机未连接」，检查：

- 手机 App 是否已登录且「手环 / 手表远控」开启；
- 小米运动健康是否已连接手环 / 手表；
- 两端包名、签名是否一致；
- 是否在小米运动健康中授权了该应用。

## 调试日志

- 设备端：`console.log`，可用 AIoT-IDE 日志或 AstroBox 日志查看。
- 手机端：

```bash
adb logcat -s QQ3Wear:V
```

官方路径的小米运动健康日志：我的 → 关于 → Debug → 拉取固件日志，
文件位于手机 `/sdcard/Android/data/com.mi.health/files/log`。

常见问题：

- **签名不一致**：interconnect 能建立但消息不通，或直接报连接错误；
  检查手机 APK 与 rpk 是否同一 keystore。
- **消息未送达**：手机端未授予 `DEVICE_MANAGER`，或前台服务被系统杀死。
- **指令超时**：车辆离线/信号差；设备不会自动重发，请刷新后确认状态。
- **寻车失败**：手机端未设置控制密码，或密码错误。
- **快应用打不开/装不上**：存储不足、固件不支持或签名冲突；先卸载旧包。

## 安全边界

- 设备端不保存车云 token、不保存控制密码；
- 控制密码仅用于手机端换取一次性控制 token，用完即清；
- 解锁/开窗/寻车等动作在设备端有二次确认；
- `Uncertain` 结果不会自动重试，避免重复执行危险动作；
- 该快应用与车控协议均为个人非官方实现，仅用于本人拥有或获授权的车辆。
