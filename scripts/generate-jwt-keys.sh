#!/usr/bin/env bash
# Generates the auth-service RSA signing key pair (3072-bit, PKCS#8 / X.509 PEM) into ./secrets/jwt.
# The private key never leaves this machine or your secret store; ./secrets is git-ignored.
# Usage: scripts/generate-jwt-keys.sh [key-id]
set -euo pipefail

KEY_ID="${1:-smartbill-$(date -u +%Y%m%d)}"
OUT_DIR="$(cd "$(dirname "$0")/.." && pwd)/secrets/jwt"
mkdir -p "$OUT_DIR"
chmod 700 "$OUT_DIR"

if [ -e "$OUT_DIR/private.pem" ]; then
  echo "Refusing to overwrite $OUT_DIR/private.pem; move it away first (rotation: keep the old public key)." >&2
  exit 1
fi

openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:3072 -out "$OUT_DIR/private.pem"
openssl pkey -in "$OUT_DIR/private.pem" -pubout -out "$OUT_DIR/public.pem"
chmod 600 "$OUT_DIR/private.pem"
chmod 644 "$OUT_DIR/public.pem"

cat <<MSG
Created $OUT_DIR/private.pem and public.pem.
Add to .env:
  AUTH_JWT_KEY_ID=$KEY_ID
MSG
