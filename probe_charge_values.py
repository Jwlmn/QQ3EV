#!/usr/bin/env python3
"""只读取值探针：确认充电相关字段的**实际值**，用于反推单位。

背景：
    probe_charge_fields.py 已确认 QQ3 车况里有这些候选字段，但
    repo/docs、六端 SDK 与测试向量里都没有它们的单位说明：
        remainingCharge / remainingFastCharge / totalCurrent / totalVoltage
        instRegenPower / fastChargingState / fastChargingGunState
        appointmentChargingStatus / electricityCall / carExecuteTime
    按名字猜单位会把「剩余分钟」当成「剩余百分比」这类错误显示出来，
    因此先取一次真实值再决定换算方式。

安全边界：
    - 只调用只读接口（/asd/v1/rt/data），绝不发送车控命令。
    - **只打印下面白名单里的字段值**，不打印 VIN、不打印 token、
      不打印其它任何字段。因此输出可以直接贴出来。
    - 验证码绑定本次会话 cookie，全流程必须单进程跑完。

用法：
    .venv/bin/python probe_charge_values.py

建议跑两次对比：
    1) 未插枪 / 未充电时
    2) 插枪充电中
    两次的值一对比，就能判断哪个字段是功率、哪个是剩余时间。
"""

import getpass
import os
import sys

from chery_vehicle_sdk import CheryClient, MacOSKeychainStore

HERE = os.path.dirname(os.path.abspath(__file__))
CAPTCHA_PNG = os.path.join(HERE, "captcha.png")

# 只取这些字段的值——白名单，绝不整包打印
WATCHED = [
    # 电量与充电状态
    "electricitySurplus",
    "chargingFlag",
    "chargingGun",
    "fastChargingState",
    "fastChargingGunState",
    "appointmentChargingStatus",
    "electricityCall",
    # 候选：剩余时间 / 功率
    "remainingCharge",
    "remainingFastCharge",
    "instRegenPower",
    # 候选：电压电流（功率 = 电压 × 电流）
    "totalVoltage",
    "totalCurrent",
    # 参照：时间与温度
    "batteryTemperature",
    "carExecuteTime",
    "time",
]


def mask(vin: str) -> str:
    return f"****{vin[-4:]}" if isinstance(vin, str) and len(vin) >= 4 else "<unknown>"


def decode_image(raw: str) -> bytes:
    import base64

    if raw.startswith("data:"):
        _, _, raw = raw.partition(",")
    raw = "".join(raw.split())
    return base64.b64decode(raw + "=" * (-len(raw) % 4))


def show_captcha(data: bytes) -> str:
    with open(CAPTCHA_PNG, "wb") as f:
        f.write(data)
    shown = CAPTCHA_PNG
    try:
        from PIL import Image

        im = Image.open(CAPTCHA_PNG).convert("RGBA")
        big = CAPTCHA_PNG.replace(".png", "_big.png")
        im.resize((im.width * 4, im.height * 4), Image.LANCZOS).save(big)
        shown = big
    except Exception:  # noqa: BLE001
        pass
    os.system(f'open "{shown}"')
    return shown


def main() -> int:
    phone = input("手机号（11位）: ").strip()
    if not (len(phone) == 11 and phone.isdigit()):
        print("手机号格式不对", file=sys.stderr)
        return 2

    with CheryClient(store=MacOSKeychainStore()) as c:
        print("→ 获取图片验证码…")
        shown = show_captcha(decode_image(c.qq_image_challenge(phone)))
        print(f"✅ 已打开验证码: {shown}")
        answer = input("图片验证码内容（直接回车=中止）: ").strip()
        if not answer:
            print("已中止，未发送短信", file=sys.stderr)
            return 2

        print("→ 发送短信（仅一次）…")
        try:
            c.send_qq_sms(phone, answer)
        except Exception as e:  # noqa: BLE001
            print(f"❌ 短信发送失败: {type(e).__name__}: {e}", file=sys.stderr)
            return 2
        print("✅ 短信已发出，请查看手机。")

        code = getpass.getpass("短信验证码: ").strip()
        if not code:
            print("未输入验证码", file=sys.stderr)
            return 2
        print("→ 登录中…")
        c.login_qq_sms(phone, code)
        print("✅ 登录成功")

        cars = c.qq_vehicles()
        if not cars:
            print("⚠️  车辆列表为空，需手工提供 VIN", file=sys.stderr)
            vin = input("VIN（17位）: ").strip()
        elif len(cars) == 1:
            vin = cars[0]["vinCode"]
        else:
            for i, car in enumerate(cars):
                print(f"   [{i}] VIN={mask(car.get('vinCode'))} 车型={car.get('carName')}")
            idx = input(f"选择车辆 [0-{len(cars) - 1}]: ").strip() or "0"
            vin = cars[int(idx)]["vinCode"]

        print(f"\n→ 读取充电相关字段值（VIN={mask(vin)}，只读）…")
        state = c.read_ntsp_state(vin)
        values = state.values

        print("\n=== 字段取值（白名单内）===")
        for key in WATCHED:
            if key in values:
                print(f"{key:28s} = {values[key]!r}")
            else:
                print(f"{key:28s} = <该车未上报>")

        print(
            "\n提示：把上面这段贴回来即可（不含 VIN / token / 其它字段）。\n"
            "若某字段本次为 65535 / 255 / 空，说明是无效哨兵，不能当读数。"
        )

    return 0


if __name__ == "__main__":
    raise SystemExit(main())
