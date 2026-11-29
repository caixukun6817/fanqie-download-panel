#!/usr/bin/env bash
set -euo pipefail
ROOT=$(cd "$(dirname "$0")" && pwd)
. "$(dirname "$0")/../tools/paths.sh"
OUTDIR=$(PROJ_OUT 番茄下载面板)
export ROOT OUTDIR
STAMP=$(date +%Y%m%d-%H%M%S)
BUILD="$ROOT/build/$STAMP"
BACKUP="$ROOT/.backup/$STAMP"
DEPS="$(dirname "$ROOT")/工具与归档/编译依赖/番茄下载面板"
export DEPS BACKUP
mkdir -p "$BUILD/classes" "$BUILD/gen" "$BUILD/dex" "$BACKUP" "$OUTDIR/安装包" "$OUTDIR/文档" "$OUTDIR/分析数据" "$ROOT/signing"
tar -czf "$BACKUP/source-before-build.tar.gz" -C "$ROOT" app scripts build.sh .todo.md README.md
python3 - <<'PY'
import os,pathlib,shutil
out=pathlib.Path(os.environ['OUTDIR'])/'安装包'
old=sorted(out.glob('*.apk'),key=lambda p:p.stat().st_mtime,reverse=True)
backup=pathlib.Path(os.environ['BACKUP'])
if old:shutil.copy2(old[0],backup/old[0].name)
PY
AAPT2=/usr/bin/aapt2
"$AAPT2" compile --dir "$ROOT/app/src/main/res" -o "$BUILD/resources.zip"
"$AAPT2" link -o "$BUILD/resources.apk" -I "$DEPS/framework-res-29.jar" --manifest "$ROOT/app/src/main/AndroidManifest.xml" --java "$BUILD/gen" --auto-add-overlay "$BUILD/resources.zip"
python3 - <<PY
import pathlib
root=pathlib.Path('$ROOT')
files=list((root/'app/src/main/java').rglob('*.java'))+list(pathlib.Path('$BUILD/gen').rglob('*.java'))
pathlib.Path('$BUILD/sources.txt').write_text('\n'.join('"'+str(p)+'"' for p in files)+'\n')
PY
javac --release 17 -encoding UTF-8 -classpath "$DEPS/android.jar:$DEPS/libxposed-api-102.0.0.jar" -d "$BUILD/classes" @"$BUILD/sources.txt"
jar --create --file "$BUILD/program.jar" -C "$BUILD/classes" .
java -Xmx768m -cp "$DEPS/r8.jar" com.android.tools.r8.D8 --release --min-api 29 --lib "$DEPS/android.jar" --classpath "$DEPS/libxposed-api-102.0.0.jar" --output "$BUILD/dex" "$BUILD/program.jar"
python3 - <<PY
import pathlib,zipfile
root=pathlib.Path('$ROOT')
with zipfile.ZipFile('$BUILD/resources.apk') as source,zipfile.ZipFile('$BUILD/unsigned.apk','w',zipfile.ZIP_DEFLATED) as out:
 for i in source.infolist():out.writestr(i,source.read(i.filename))
 for p in pathlib.Path('$BUILD/dex').glob('*.dex'):out.write(p,p.name)
 for p in (root/'app/src/main/resources').rglob('*'):
  if p.is_file():out.write(p,str(p.relative_to(root/'app/src/main/resources')))
PY
zipalign -f -p 4 "$BUILD/unsigned.apk" "$BUILD/aligned.apk"
if [ ! -r "$ROOT/signing/fanqie-panel.jks" ] || [ ! -r "$ROOT/signing/password" ] || [ ! -r "$ROOT/signing/certificate-sha256.txt" ]; then
    printf '%s\n' '缺少原项目签名材料；停止升级构建，不重新生成签名。' >&2
    exit 1
fi
APK="$OUTDIR/安装包/番茄下载面板_0.1.7_${STAMP}_api102.apk"
IFS= read -r FQ_SIGNING_PASS < "$ROOT/signing/password"
export FQ_SIGNING_PASS
apksigner sign --ks "$ROOT/signing/fanqie-panel.jks" --ks-key-alias fanqie-panel --ks-pass env:FQ_SIGNING_PASS --key-pass env:FQ_SIGNING_PASS --v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled true --out "$APK" "$BUILD/aligned.apk"
unset FQ_SIGNING_PASS
apksigner verify --verbose --print-certs "$APK" > "$BUILD/signature.txt"
# The default verifier selects v3 for minSdk29; constrain API24-27 to inspect v2 separately.
apksigner verify --verbose --print-certs --min-sdk-version 24 --max-sdk-version 27 "$APK" > "$BUILD/signature-v2.txt"
zipalign -c -p 4 "$APK"
aapt dump badging "$APK" > "$BUILD/badging.txt"
aapt dump xmltree "$APK" AndroidManifest.xml > "$BUILD/manifest.txt"
python3 "$ROOT/scripts/check_apk.py" "$APK" "$BUILD"
printf '%s\n' "$APK" > "$ROOT/latest-apk.txt"
printf 'BUILT_APK=%s\n' "$APK"
