#!/bin/bash
# 署名鍵を作り、GitHub の Secrets に登録する（最初の1回だけ、本人が実行する）
set -euo pipefail
REPO="${1:?使い方: setup-signing.sh ユーザー名/リポジトリ名}"
GH="${GH:-gh}"
DIR="$HOME/nikka-signing"
KEYTOOL="${KEYTOOL:-keytool}"

if [ -e "$DIR/nikka-release.jks" ]; then
  echo "既にある鍵を使います: $DIR"
else
  mkdir -p "$DIR"
  chmod 700 "$DIR"
  umask 077
  LC_ALL=C tr -dc 'A-Za-z0-9' < /dev/urandom | head -c 32 > "$DIR/password.txt" || true
  "$KEYTOOL" -genkeypair -keystore "$DIR/nikka-release.jks" -storetype PKCS12 \
    -alias nikka -keyalg RSA -keysize 4096 -validity 10000 -dname "CN=Nikka" \
    -storepass:file "$DIR/password.txt" -keypass:file "$DIR/password.txt"
fi

base64 < "$DIR/nikka-release.jks" | "$GH" secret set KEYSTORE_BASE64 --repo "$REPO"
"$GH" secret set KEYSTORE_PASSWORD --repo "$REPO" < "$DIR/password.txt"
"$GH" secret set KEY_PASSWORD --repo "$REPO" < "$DIR/password.txt"
printf 'nikka' | "$GH" secret set KEY_ALIAS --repo "$REPO"

echo
echo "完了しました。$DIR フォルダを、このパソコン以外の安全な場所にもコピーしてください。"
echo "この鍵を失うと、インストール済みのアプリを上書き更新できなくなります。"
