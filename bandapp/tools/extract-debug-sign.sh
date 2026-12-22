#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
KEYSTORE="${ANDROID_DEBUG_KEYSTORE:-$HOME/.android/debug.keystore}"
STORE_PASS="${ANDROID_DEBUG_STORE_PASS:-android}"
ALIAS="${ANDROID_DEBUG_ALIAS:-androiddebugkey}"
TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT

if [[ ! -f "$KEYSTORE" ]]; then
  echo "debug keystore not found: $KEYSTORE" >&2
  exit 1
fi

keytool -importkeystore \
  -srckeystore "$KEYSTORE" \
  -srcstorepass "$STORE_PASS" \
  -srcalias "$ALIAS" \
  -destkeystore "$TMP/debug.p12" \
  -deststoretype PKCS12 \
  -deststorepass "$STORE_PASS" \
  -destkeypass "$STORE_PASS" >/dev/null 2>&1

openssl pkcs12 -nodes -in "$TMP/debug.p12" -passin "pass:$STORE_PASS" -out "$TMP/debug.pem" >/dev/null 2>&1

mkdir -p "$ROOT/sign/debug"
python3 - "$TMP/debug.pem" "$ROOT/sign/debug" <<'PY'
import pathlib, re, sys

src, out = pathlib.Path(sys.argv[1]).read_text(), pathlib.Path(sys.argv[2])
private = re.search(r"-----BEGIN PRIVATE KEY-----.*?-----END PRIVATE KEY-----", src, re.S)
cert = re.search(r"-----BEGIN CERTIFICATE-----.*?-----END CERTIFICATE-----", src, re.S)
if not private or not cert:
    raise SystemExit("private key or certificate not found in p12 output")
(out / "private.pem").write_text(private.group(0) + "\n")
(out / "certificate.pem").write_text(cert.group(0) + "\n")
print("wrote", out / "private.pem")
print("wrote", out / "certificate.pem")
PY
