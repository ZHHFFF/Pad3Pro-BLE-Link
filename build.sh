#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
: "${ANDROID_HOME:?Android SDK root}"
: "${JAVA_HOME:?JDK root}"
tools="$ANDROID_HOME/build-tools/${BUILD_TOOLS_VERSION:-35.0.0}"
api="$ANDROID_HOME/platforms/android-35/android.jar"
version=$(sed -n 's/^version=//p' module/module.prop)
destination="$PWD/Pad3Pro-BLE-Link-$version.zip"
temporary=$(mktemp -d "$PWD/.build.XXXXXXXX")
trap 'rm -rf "$temporary"' EXIT
mkdir "$temporary/classes" "$temporary/module"
"$JAVA_HOME/bin/javac" --release 11 -cp "$api" -d "$temporary/classes" KeyboardTarget.java PadLink.java
"$tools/d8" --min-api 34 --lib "$api" --output "$temporary" "$temporary/classes/"*.class
cp module/{module.prop,customize.sh,service.sh,action.sh,common.sh} "$temporary/module/"
cp "$temporary/classes.dex" "$temporary/module/padlink.dex"
chmod 444 "$temporary/module/padlink.dex"
chmod 644 "$temporary/module/module.prop"
chmod 755 "$temporary/module/"*.sh
(
    cd "$temporary/module"
    TZ=UTC touch -t 202601010000.00 ./*
    TZ=UTC zip -Xq "$temporary/module.zip" module.prop customize.sh common.sh service.sh action.sh padlink.dex
)
mv "$temporary/module.zip" "$destination"
echo "$destination"
