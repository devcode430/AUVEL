#!/bin/sh
# Download the binary assets (fonts, icons, on-device models, native
# libraries, Gradle wrapper jar) that are not stored as text in git,
# and unpack them into place so the project builds from a clone.
set -e
cd "$(dirname "$0")/.."
URL="https://github.com/devcode430/AUVEL/releases/download/v1.11.9/auvel-source-assets.zip"
SHA256="4b482b75b50583df68b7247f30dfe2c9b5199f65a29037d13a8ca7e9437f7c33"
echo "Downloading $URL"
curl -fL -o auvel-source-assets.zip "$URL"
if command -v sha256sum >/dev/null 2>&1; then
  echo "$SHA256  auvel-source-assets.zip" | sha256sum -c -
elif command -v shasum >/dev/null 2>&1; then
  echo "$SHA256  auvel-source-assets.zip" | shasum -a 256 -c -
fi
unzip -o auvel-source-assets.zip
rm auvel-source-assets.zip
echo "Assets in place. Now run: sh gradlew :app:assembleProdOptimized"
