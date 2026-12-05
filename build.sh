#!/usr/bin/env bash
set -euo pipefail
ROOT=$(cd "$(dirname "$0")" && pwd)
. "$(dirname "$0")/../tools/paths.sh"
OUTDIR=$(PROJ_OUT 番茄下载面板)
DEPS="$(dirname "$ROOT")/工具与归档/编译依赖/番茄下载面板"
STAMP=$(date +%Y%m%d-%H%M%S)
BUILD="$ROOT/build/$STAMP"
BACKUP="$ROOT/.backup/compose-release-$STAMP"
export ROOT OUTDIR DEPS BUILD BACKUP
for required in signing/fanqie-panel.jks signing/password signing/certificate-sha256.txt gradlew local.properties scripts/archive-build-inputs.init.gradle; do
    if [ ! -r "$ROOT/$required" ]; then
        printf '缺少构建文件：%s；停止构建。\n' "$required" >&2
        exit 1
    fi
done
mkdir -p "$BUILD" "$BACKUP" "$OUTDIR/安装包" "$OUTDIR/文档" "$OUTDIR/分析数据"
python3 - <<'PY'
import os,pathlib,shutil,hashlib,json,tarfile
root=pathlib.Path(os.environ['ROOT']);backup=pathlib.Path(os.environ['BACKUP'])
files=[p for p in root.iterdir() if p.is_file() and p.name not in ['latest-apk.txt','build-report.json']]
for folder in ['app/src','scripts','gradle']:
 if (root/folder).exists():files.extend(p for p in (root/folder).rglob('*') if p.is_file())
files.extend(root/folder for folder in ['app/build.gradle.kts','app/gradle.lockfile','app/buildscript-gradle.lockfile'] if (root/folder).is_file())
files=sorted(set(files))
manifest=[]
with tarfile.open(backup/'source-before-build.tar.gz','w:gz') as archive:
 for p in files:
  archive.add(p,arcname=str(p.relative_to(root)),recursive=False)
  manifest.append({'path':str(p.relative_to(root)),'sha256':hashlib.sha256(p.read_bytes()).hexdigest()})
old=sorted((pathlib.Path(os.environ['OUTDIR'])/'安装包').glob('*.apk'),key=lambda p:p.stat().st_mtime,reverse=True)
if old:shutil.copy2(old[0],backup/old[0].name)
(backup/'before.json').write_text(json.dumps({'files':manifest,'lastApk':old[0].name if old else None},ensure_ascii=False,indent=2))
PY
IFS= read -r FQ_SIGNING_PASS < "$ROOT/signing/password"
export FQ_SIGNING_PASS
trap 'unset FQ_SIGNING_PASS' EXIT
export ANDROID_HOME="$DEPS/toolchain/android-sdk"
export ANDROID_SDK_ROOT="$ANDROID_HOME"
export LIBXPOSED_API_JAR="$DEPS/libxposed-api-102.0.0.jar"
# No unit, instrumentation or device tasks are run by this entry.
if ! bash "$ROOT/gradlew" --no-daemon --console=plain --max-workers=2 -I "$ROOT/scripts/archive-build-inputs.init.gradle" -Pandroid.aapt2FromMavenOverride="$DEPS/toolchain/android-sdk/build-tools/37.0.0/aapt2" -PresolvedDependencyOutput="$DEPS/resolved" "$@" :app:assembleRelease > "$BUILD/gradle.log" 2>&1; then
    python3 - "$BUILD/gradle.log" <<'PY'
import pathlib,sys
lines=pathlib.Path(sys.argv[1]).read_text(errors='replace').splitlines()
print('\n'.join(lines[-100:]))
PY
    exit 1
fi
unset FQ_SIGNING_PASS
SOURCE_APK="$ROOT/app/build/outputs/apk/release/app-release.apk"
if [ ! -s "$SOURCE_APK" ]; then
    printf '%s\n' 'Gradle未生成预期release安装包。' >&2
    exit 1
fi
STAGED_APK="$BUILD/番茄助手_0.2.8_${STAMP}_api102.apk"
cp "$SOURCE_APK" "$STAGED_APK"
apksigner verify --verbose --print-certs "$STAGED_APK" > "$BUILD/signature.txt"
apksigner verify --verbose --print-certs --min-sdk-version 24 --max-sdk-version 27 "$STAGED_APK" > "$BUILD/signature-v2.txt"
zipalign -c -p 4 "$STAGED_APK"
aapt dump badging "$STAGED_APK" > "$BUILD/badging.txt"
aapt dump xmltree "$STAGED_APK" AndroidManifest.xml > "$BUILD/manifest.txt"
python3 "$ROOT/scripts/check_apk.py" "$STAGED_APK" "$BUILD"
APK="$OUTDIR/安装包/$(basename "$STAGED_APK")"
export APK
python3 - <<'PY'
import pathlib,os,shutil,json,hashlib
build=pathlib.Path(os.environ['BUILD']);root=pathlib.Path(os.environ['ROOT']);apk=pathlib.Path(os.environ['APK'])
report=json.loads((build/'build-report.json').read_text())
shutil.copy2(report['artifact'],apk)
assert hashlib.sha256(apk.read_bytes()).hexdigest()==report['sha256']
report['artifact']=str(apk)
for p in [build/'build-report.json',root/'build-report.json']:
 p.write_text(json.dumps(report,ensure_ascii=False,indent=2)+'\n')
(root/'latest-apk.txt').write_text(str(apk)+'\n')
print('BUILT_APK='+str(apk))
PY
