#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")"
TC="${TC:?Set TC to the folder with aapt2, android.jar, r8.jar, apksig.jar and zxing.jar}"
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
rm -rf out/gen out/classes out/dex out/*.apk out/*.zip out/*.jar && mkdir -p out/gen out/classes out/dex
$TC/aapt2 compile --dir res -o out/res.zip
$TC/aapt2 link -I $TC/android.jar --manifest AndroidManifest.xml -A assets --java out/gen \
  --min-sdk-version 35 --target-sdk-version 37 -o out/base.apk out/res.zip
javac -nowarn --release 17 -encoding utf-8 -cp $TC/android.jar:$TC/zxing.jar -d out/classes $(find src out/gen -name '*.java')
(cd out/classes && jar cf ../app.jar .)
java -cp $TC/r8.jar com.android.tools.r8.D8 --release --min-api 35 --lib $TC/android.jar --lib "$(dirname "$(dirname "$(readlink -f "$(which javac)")")")" --output out/dex out/app.jar $TC/zxing.jar
cp out/base.apk out/unsigned.apk && (cd out/dex && zip -q -X ../unsigned.apk classes*.dex)
[ -f ../ferrylane.p12 ] || { umask 077; openssl rand -hex 16 > ../ferrylane.pass
  keytool -genkeypair -keystore ../ferrylane.p12 -storetype PKCS12 -storepass "$(cat ../ferrylane.pass)" \
  -alias ferrylane -keyalg RSA -keysize 3072 -validity 10000 -dname "CN=Ferrylane"; }
KS_PASS="$(cat ../ferrylane.pass)" java -cp $TC/apksig.jar Sign.java ../ferrylane.p12 out/unsigned.apk out/Ferrylane.apk
