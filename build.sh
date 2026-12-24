#!/usr/bin/env bash
set -eu
tools=${BUILD_TOOLS:-${ANDROID_HOME:-}/build-tools/35.0.0}
android=${ANDROID_JAR:-${ANDROID_HOME:-}/platforms/android-35/android.jar}
mkdir -p build/{classes,test,dex}
javac -d build/test src/Motion.java src/Bubbles.java src/Contrast.java test/*.java
java -ea -cp build/test app.sway.cues.ContrastTest
java -ea -cp build/test app.sway.cues.MotionTest
java -ea -cp build/test app.sway.cues.BubblesTest
java -cp build/test app.sway.cues.Trace > assets/traces.js
"$tools/aapt2" compile --dir res -o build/res.zip
"$tools/aapt2" link --manifest AndroidManifest.xml -I "$android" -A assets -o build/base.apk build/res.zip
javac --release 11 -classpath "$android" -d build/classes src/*.java
"$tools/d8" --lib "$android" --min-api 26 --output build/dex build/classes/app/sway/cues/*.class
jar uf build/base.apk -C build/dex classes.dex
"$tools/zipalign" -f 4 build/base.apk build/aligned.apk
if [ ! -f build/debug.jks ]; then
    keytool -genkeypair -keystore build/debug.jks -storepass android -alias debug -keyalg RSA -validity 3650 -dname CN=SwayDebug
fi
"$tools/apksigner" sign --ks build/debug.jks --ks-pass pass:android --out build/Sway.apk build/aligned.apk
"$tools/apksigner" verify --verbose build/Sway.apk
