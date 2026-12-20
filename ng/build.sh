#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
bt=${BUILD_TOOLS:-"$ANDROID_HOME/build-tools/35.0.0"}
jar=${ANDROID_JAR:-"$ANDROID_HOME/platforms/android-35/android.jar"}
key=${NG_KEY:?Set NG_KEY to a private keystore path outside the source tree}
: "${NG_PASS:?Provide signing password via environment}"
mkdir -p dist
work=$(mktemp -d)
trap 'rm -rf -- "$work"' EXIT
mkdir "$work/classes" "$work/dex"
"$bt/aapt2" compile --dir res -o "$work/res.zip"
"$bt/aapt2" link -I "$jar" --manifest AndroidManifest.xml -A assets -o "$work/raw.apk" "$work/res.zip"
java -m jdk.compiler/com.sun.tools.javac.Main -encoding UTF-8 -source 8 -target 8 -bootclasspath "$jar:$bt/core-lambda-stubs.jar" -d "$work/classes" src/*.java
"$bt/d8" --lib "$jar" --min-api 26 --output "$work/dex" "$work"/classes/fi/frnit/ng/preview12/*.class
python3 -c 'import sys,zipfile; zipfile.ZipFile(sys.argv[1],"a").write(sys.argv[2],"classes.dex")' "$work/raw.apk" "$work/dex/classes.dex"
"$bt/zipalign" -f 4 "$work/raw.apk" "$work/aligned.apk"
if [[ ! -e "$key" ]]; then
 keytool -genkeypair -keystore "$key" -storepass:env NG_PASS -alias ng12 -keyalg RSA -keysize 3072 -validity 3650 -dname "CN=NG Test"
fi
apk=dist/NG-1.3-test1.apk
"$bt/apksigner" sign --ks "$key" --ks-pass env:NG_PASS --out "$apk" "$work/aligned.apk"
"$bt/apksigner" verify --verbose --print-certs "$apk"
"$bt/zipalign" -c 4 "$apk"
"$bt/aapt" dump badging "$apk" | head -12 || true
