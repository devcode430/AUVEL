#!/bin/sh
# Download the binary assets (fonts, icons, on-device models, native
# libraries, Gradle wrapper jar) that are not stored as text in git,
# and unpack them into place so the project builds from a clone.
set -e
cd "$(dirname "$0")/.."
URL="https://github.com/devcode430/AUVEL/releases/download/v1.11.9/auvel-source-assets.zip"
echo "Downloading $URL"
curl -L -o auvel-source-assets.zip "$URL"
unzip -o auvel-source-assets.zip
rm auvel-source-assets.zip
echo "Assets in place. Now run: ./gradlew :app:assembleProdOptimized"
