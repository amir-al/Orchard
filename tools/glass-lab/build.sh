#!/usr/bin/env bash
set -euo pipefail
cd "$(git rev-parse --show-toplevel)"
umask 077
sdk="${ANDROID_HOME:?}"
tools="$sdk/build-tools/36.0.0"
jar="$sdk/platforms/android-36/android.jar"
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
mkdir -p "$work/classes" "$work/dex" "$work/annotations/androidx/annotation" dist-glass-lab
# Compile-only annotation declaration: not used at runtime. The real app uses AndroidX.
cat > "$work/annotations/androidx/annotation/RequiresApi.java" <<'JAVA'
package androidx.annotation;
@java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.SOURCE)
public @interface RequiresApi { int value(); }
JAVA
src=TMessagesProj/src/main/java
glass="$src/uz/unnarsx/cherrygram/glass"
capture="$src/org/telegram/ui/Components/blur3/capture"
javac --release 17 -encoding UTF-8 -classpath "$jar" -d "$work/classes" \
  "$work/annotations/androidx/annotation/RequiresApi.java" \
  "$glass/GlassFrameGate.java" "$glass/GlassSurfaceGeometry.java" "$glass/GlassShaders.java" "$glass/LegacyGlassSession.java" \
  "$capture/IBlur3Capture.java" "$capture/IBlur3Hash.java" tools/glass-lab/OfflineGlassLabActivity.java
mapfile -d '' classes < <(find "$work/classes" -name '*.class' -print0)
"$tools/d8" --min-api 29 --lib "$jar" --output "$work/dex" "${classes[@]}"
"$tools/aapt2" link -I "$jar" --manifest tools/glass-lab/AndroidManifest.xml -o "$work/unsigned.apk"
(cd "$work/dex" && zip -q "$work/unsigned.apk" classes*.dex)
"$tools/zipalign" -f -p 4 "$work/unsigned.apk" "$work/aligned.apk"
pass="$(openssl rand -hex 24)"
keytool -genkeypair -keystore "$work/preview.p12" -storetype PKCS12 -storepass "$pass" -keypass "$pass" -alias orchard-lab -keyalg RSA -keysize 2048 -validity 365 -dname "CN=Orchard Offline Glass Lab CI" >/dev/null 2>&1
"$tools/apksigner" sign --ks "$work/preview.p12" --ks-pass "pass:$pass" --key-pass "pass:$pass" --out dist-glass-lab/Orchard-Glass-Lab.apk "$work/aligned.apk"
"$tools/apksigner" verify --verbose --print-certs dist-glass-lab/Orchard-Glass-Lab.apk
"$tools/aapt" dump badging dist-glass-lab/Orchard-Glass-Lab.apk > "$work/badging.txt"
grep -q "package: name='io.github.amiral.orchard.glasslab'" "$work/badging.txt"
grep -q "sdkVersion:'29'" "$work/badging.txt"
if grep -q '^uses-permission:' "$work/badging.txt"; then echo "Unexpected permission"; exit 1; fi
# Include source provenance and attribution beside the APK.
printf '%s\n' "$(git rev-parse HEAD)" > dist-glass-lab/SOURCE_COMMIT.txt
cp third_party/Prismal/LICENSE dist-glass-lab/PRISMAL_LICENSE.txt
cp third_party/QWEA0/LICENSE dist-glass-lab/QWEA0_LICENSE.txt
cp third_party/Kyant/LICENSE dist-glass-lab/KYANT_LICENSE.txt
for f in third_party/Kyant/NOTICE*; do if [[ -f "$f" ]]; then cp "$f" dist-glass-lab/KYANT_NOTICE.txt; fi; done
(cd dist-glass-lab && sha256sum Orchard-Glass-Lab.apk > SHA256SUMS.txt)
