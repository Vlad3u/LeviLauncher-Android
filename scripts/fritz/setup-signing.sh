#!/usr/bin/env bash
# Generate or reuse the owner's key; upload it only as encrypted GitHub Actions secrets.
set -euo pipefail
umask 077
repo=Vlad3u/LeviLauncher-Android
keydir="$HOME/.local/share/fritz-levilauncher/signing"
key="$keydir/fritz-release.p12"
mkdir -p "$keydir"
chmod 700 "$keydir"
if command -v keytool >/dev/null; then
  kt=keytool
else
  kt="$HOME/.local/opt/android-studio/jbr/bin/keytool"
fi
[[ "$kt" == keytool || -x "$kt" ]] || { echo 'Java keytool not found.' >&2; exit 1; }
gh auth status --hostname github.com
read -rsp 'Keystore password (at least 12 characters; keep it offline): ' FRITZ_KEYSTORE_PASSWORD; echo
[[ ${#FRITZ_KEYSTORE_PASSWORD} -ge 12 ]] || { echo 'Password too short.' >&2; exit 1; }
export FRITZ_KEYSTORE_PASSWORD
trap 'unset FRITZ_KEYSTORE_PASSWORD confirm' EXIT
if [[ ! -f "$key" ]]; then
  read -rsp 'Repeat password: ' confirm; echo
  [[ "$confirm" == "$FRITZ_KEYSTORE_PASSWORD" ]] || { echo 'Passwords differ.' >&2; exit 1; }
  unset confirm
  "$kt" -genkeypair -alias fritz -keyalg RSA -keysize 3072 -validity 10000 -storetype PKCS12 \
    -keystore "$key" -storepass:env FRITZ_KEYSTORE_PASSWORD -keypass:env FRITZ_KEYSTORE_PASSWORD \
    -dname 'CN=Fritz Fork Android Signing'
else
  echo 'Reusing existing key; not generating a new certificate.'
fi
chmod 600 "$key"
"$kt" -list -keystore "$key" -storetype PKCS12 -alias fritz -storepass:env FRITZ_KEYSTORE_PASSWORD
printf 'Upload key and password to encrypted Actions secrets for %s? [y/N] ' "$repo"
read -r reply
[[ "$reply" == y || "$reply" == Y ]] || { echo "Key retained locally: $key"; exit 0; }
base64 -w0 "$key" | gh secret set FRITZ_KEYSTORE_B64 --repo "$repo"
printf '%s' "$FRITZ_KEYSTORE_PASSWORD" | gh secret set FRITZ_KEYSTORE_PASSWORD --repo "$repo"
echo "Secrets configured. Back up $key and its password separately; never commit them."
