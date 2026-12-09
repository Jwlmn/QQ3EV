#!/usr/bin/env python3
"""只读字段探针：确认 QQ3 车况接口到底有没有「充电功率 / 剩余充满时间」。

背景：
    电量管理页需要展示充电功率与剩余充满时间，但在代码库、SDK 六端实现
    和 repo/docs 里都找不到这两个字段的登记。按猜测键名解析要么永远显示
    「—」，要么把 `remainingCharge` 这类带 65535 哨兵的字段误当真实读数。
    因此先用本脚本确认真实键名，再决定是否接入。

安全边界：
    - 只调用只读接口（/asd/v1/rt/data），绝不发送任何车控命令。
    - **只打印字段名**，不打印任何字段值、不打印 VIN、不打印 token。
      因此本脚本输出可以直接贴出来讨论。
    - 验证码绑定本次会话 cookie，全流程必须单进程跑完。

用法：
    .venv/bin/python probe_charge_fields.py

输出示例：
    === 与充电/电池相关的字段名 ===
    electricitySurplus
    chargingFlag
    ...
    === 全部字段名（按字母序）===
    ...
"""

import getpass
import os
import sys

from chery_vehicle_sdk import CheryClient, MacOSKeychainStore

HERE = os.path.dirname(os.path.abspath(__file__))
CAPTCHA_PNG = os.path.join(HERE, "captcha.png")

# 关注的关键词：命中即说明可能承载充电功率 / 剩余时间 / 电压电流
INTEREST = (
    "charg", "power", "current", "curren", "volt", "amp",
    "remain", "left", "time", "min", "soc", "batt", "energy", "endurance",
)


def mask(vin: str) -> str:
    return f"****{vin[-4:]}" if isinstance(vin, str) and len(vin) >= 4 else "<unknown>"


def decode_image(raw: str) -> bytes:
    """服务端返回 data URL 前缀，剥掉后补齐 padding 再解码。"""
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
        # ---- 1. 图片验证码 ----
        print("→ 获取图片验证码…")
        shown = show_captcha(decode_image(c.qq_image_challenge(phone)))
        print(f"✅ 已打开验证码: {shown}")
        answer = input("图片验证码内容（直接回车=中止）: ").strip()
        if not answer:
            print("已中止，未发送短信", file=sys.stderr)
            return 2

        # ---- 2. 发送短信（一次，不重试）----
        print("→ 发送短信（仅一次）…")
        try:
            c.send_qq_sms(phone, answer)
        except Exception as e:  # noqa: BLE001
            print(f"❌ 短信发送失败: {type(e).__name__}: {e}", file=sys.stderr)
            print("   （图片验证码可能识别错误，请重跑换一张图）", file=sys.stderr)
            return 2
        print("✅ 短信已发出，请查看手机。")

        # ---- 3. 短信登录 ----
        code = getpass.getpass("短信验证码: ").strip()
        if not code:
            print("未输入验证码", file=sys.stderr)
            return 2
        print("→ 登录中…")
        c.login_qq_sms(phone, code)
        print("✅ 登录成功")

        # ---- 4. 车辆发现 ----
        cars = c.qq_vehicles()
        if not cars:
            print("⚠️  车辆列表为空（授权账号常见），需手工提供 VIN", file=sys.stderr)
            vin = input("VIN（17位）: ").strip()
        elif len(cars) == 1:
            vin = cars[0]["vinCode"]
        else:
            for i, car in enumerate(cars):
                print(f"   [{i}] VIN={mask(car.get('vinCode'))} 车型={car.get('carName')}")
            idx = input(f"选择车辆 [0-{len(cars) - 1}]: ").strip() or "0"
            vin = cars[int(idx)]["vinCode"]

        # ---- 5. 车况：只取键名 ----
        print(f"\n→ 读取车况字段名（VIN={mask(vin)}，只读）…")
        state = c.read_ntsp_state(vin)
        keys = sorted(state.values.keys())

        hits = [k for k in keys if any(w in k.lower() for w in INTEREST)]
        print(f"\n=== 与充电/电池/时间相关的字段名（{len(hits)} 个）===")
        for k in hits:
            print(k)

        print(f"\n=== 全部字段名（共 {len(keys)} 个，按字母序）===")
        for k in keys:
            print(k)

        print(
            "\n提示：把上面两份清单贴回来即可。本脚本不输出任何字段值。\n"
            "若清单里没有功率/剩余时间类字段，则说明该车不上报，"
            "电量管理页不应显示这两项。"
        )

    return 0


if __name__ == "__main__":
    raise SystemExit(main())
