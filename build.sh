#!/usr/bin/env bash
# Direct SDK build. Use JDK 17+, Android platform and build-tools 35.
set -euo pipefail
cd "$(dirname "$0")"
tools="${BUILD_TOOLS:-$ANDROID_HOME/build-tools/35.0.0}"
sdk="${ANDROID_JAR:-$ANDROID_HOME/platforms/android-35/android.jar}"
src=app/src/main
out=$(mktemp -d "$PWD/build.XXXXXXXX")
mkdir -p "$out/classes" "$out/gen"
"$tools/aapt2" compile --dir "$src/res" -o "$out/res.zip"
"$tools/aapt2" link -o "$out/base.apk" -I "$sdk" --manifest "$src/AndroidManifest.xml" --java "$out/gen" "$out/res.zip"
if [ -n "${ECJ:-}" ]; then compiler=(java -jar "$ECJ" -8 -proc:none); else compiler=(javac -source 8 -target 8); fi
"${compiler[@]}" -encoding UTF-8 -bootclasspath "$sdk:$tools/core-lambda-stubs.jar" -d "$out/classes" $(find "$src/java" "$out/gen" -name '*.java')
"$tools/d8" --min-api 26 --lib "$sdk" --output "$out" $(find "$out/classes" -name '*.class')
(cd "$out"; zip -q base.apk classes.dex)
"$tools/zipalign" -f 4 "$out/base.apk" "$out/aligned.apk"
key="${KEYSTORE:-$HOME/.android/fluxbit-test.jks}"
mkdir -p "$(dirname "$key")"
if [ ! -f "$key" ]; then
  keytool -genkeypair -keystore "$key" -storepass android -keypass android -alias fluxbit -keyalg RSA -keysize 2048 -validity 10000 -dname 'CN=Fluxbit local test'
fi
"$tools/apksigner" sign --ks "$key" --ks-pass pass:android --out "$PWD/Fluxbit-2.0.apk" "$out/aligned.apk"
"$tools/apksigner" verify --verbose "$PWD/Fluxbit-2.0.apk"
