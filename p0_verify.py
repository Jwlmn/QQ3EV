#!/usr/bin/env python3
"""P0 只读验证：QQ 登录 + 车辆发现 + 车况读取（单进程完成）。

安全边界：
- 只调用只读接口，绝不发送任何车控命令。
- 不打印 token / 完整 VIN / 经纬度。
- 验证码绑定本次会话 cookie，因此整个流程必须在一个进程内跑完。

用法：
    .venv/bin/python p0_verify.py
"""
import base64
import getpass
import json
import os
import sys

from chery_vehicle_sdk import CheryClient, MacOSKeychainStore

HERE = os.path.dirname(os.path.abspath(__file__))
CAPTCHA_PNG = os.path.join(HERE, "captcha.png")


def mask(vin: str) -> str:
    return f"****{vin[-4:]}" if isinstance(vin, str) and len(vin) >= 4 else "<unknown>"


def decode_image(raw: str) -> bytes:
    """服务端返回 data URL 前缀，剥掉后补齐 padding 再解码。"""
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
        data = decode_image(c.qq_image_challenge(phone))
        shown = show_captcha(data)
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
            print("   （图片验证码可能识别错误，请重跑本脚本换一张图）", file=sys.stderr)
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

        # ---- 4. 车辆发现（只读）----
        print("→ 读取车辆列表…")
        cars = c.qq_vehicles()
        print(f"✅ 发现 {len(cars)} 辆车")
        if not cars:
            print("⚠️  列表为空：授权账号属正常，需手工提供 VIN", file=sys.stderr)
            return 3
        for i, car in enumerate(cars):
            print(f"   [{i}] VIN={mask(car.get('vinCode'))}  "
                  f"车型={car.get('carName')}  默认={car.get('isDefault')}")

        if len(cars) == 1:
            vin = cars[0]["vinCode"]
        else:
            idx = input(f"选择车辆 [0-{len(cars) - 1}]: ").strip() or "0"
            vin = cars[int(idx)]["vinCode"]

        # ---- 5. 车况（只读）----
        print(f"\n→ 读取车况（VIN={mask(vin)}，只读）…")
        state = c.read_ntsp_state(vin)
        print("✅ 车况读取成功\n")
        print("=== 车况摘要 ===")
        print(json.dumps(state.summary(), ensure_ascii=False, indent=2, default=str))

        print("\n=== 服务端权限（决定哪些按钮可用）===")
        try:
            perms = c.permissions(vin)
            print(json.dumps(perms, ensure_ascii=False, indent=2, default=str)[:4000])
        except Exception as e:  # noqa: BLE001
            print(f"权限查询失败（不影响车况）: {type(e).__name__}: {e}")

    return 0


if __name__ == "__main__":
    raise SystemExit(main())
