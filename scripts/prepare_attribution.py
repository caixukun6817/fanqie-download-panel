#!/usr/bin/env python3
"""Build attribution from resolved release artifacts; does not execute application code."""
from pathlib import Path
from datetime import datetime
from io import BytesIO
import hashlib,json,re,shutil,xml.etree.ElementTree as ET,zipfile

ROOT=Path(__file__).resolve().parents[1]
INVENTORY=ROOT/'build/dependency-inventory.json'
source=json.loads(INVENTORY.read_text())
resolved=Path(source['resolvedRoot'])
manifest=json.loads((ROOT/'THIRD_PARTY.json').read_text())
# Keep historical input provenance instead of replacing missing records with new SDK facts.
items=[item for item in manifest['items'] if item.get('scope')!='bundled-runtime']
for item in items:
    if item['name']=='Miuix UI（视觉参考）':
        item['name']='Miuix UI（0.1.8历史视觉参考）'
        item['scope']='historical-ui-design-reference'
        item['modified']='0.1.8仅参考视觉方向且未链接组件；0.1.9实际链接的Miuix运行库单独列于bundled-runtime条目。'
    if item['name'] in ['Android API35编译桩','Android API29资源/桩制品','D8 / R8']:
        item['scope']='historical-build-input'
        item['modified']='0.1.8及此前的历史构建输入；'+item['modified'] if not item['modified'].startswith('0.1.8') else item['modified']

assets=ROOT/'app/src/main/assets/licenses'
assets.mkdir(parents=True,exist_ok=True)
ns={'m':'http://maven.apache.org/POM/4.0.0'}
rows=[]
native=[]
embedded=[]
missing=[]
def sha(path): return hashlib.sha256(path.read_bytes()).hexdigest()
def name(element,path):
    result=element.find('m:'+path.replace('/','/m:'),ns)
    return result.text.strip() if result is not None and result.text else ''
def preserve_notice(coordinate, source_path, data):
    if not re.search(r'(?i)(?:^|/)(?:license|licence|notice|copyright)(?:[._-][^/]*)?(?:\.txt|\.md)?$',source_path):
        return
    safe=re.sub(r'[^A-Za-z0-9_.-]','_',coordinate+'__'+source_path)
    target=assets/'upstream'/safe
    target.parent.mkdir(parents=True,exist_ok=True)
    if target.exists():assert target.read_bytes()==data,target
    else:target.write_bytes(data)
    embedded.append({'coordinate':coordinate,'source':source_path,'asset':'licenses/upstream/'+safe,'sha256':hashlib.sha256(data).hexdigest()})
for artifact in source['artifacts']:
    if 'releaseRuntimeClasspath' not in artifact['configurations']:continue
    coordinate=':'.join(artifact[key] for key in ['group','name','version'])
    file=resolved/artifact['file']
    assert sha(file)==artifact['sha256'],coordinate
    pomPath=artifact.get('pom')
    if not pomPath:
        missing.append(coordinate+' POM');continue
    pom=resolved/pomPath
    assert sha(pom)==artifact['pomSha256'],coordinate+' POM'
    doc=ET.parse(pom).getroot()
    licenseDoc=doc
    parentEvidence=None
    if not doc.findall('m:licenses/m:license',ns) and coordinate=='com.google.guava:listenablefuture:1.0':
        assert name(doc,'parent/groupId')=='com.google.guava' and name(doc,'parent/artifactId')=='guava-parent' and name(doc,'parent/version')=='26.0-android'
        parent=Path(source['gradleUserHome'])/'caches/modules-2/files-2.1/com.google.guava/guava-parent/26.0-android/a2c0df489614352b7e8e503e274bd1dee5c42a64/guava-parent-26.0-android.pom'
        licenseDoc=ET.parse(parent).getroot()
        parentEvidence={'coordinate':'com.google.guava:guava-parent:26.0-android','sha256':sha(parent),'url':'https://repo.maven.apache.org/maven2/com/google/guava/guava-parent/26.0-android/guava-parent-26.0-android.pom'}
        parentTarget=resolved/'com/google/guava/guava-parent/26.0-android'/parent.name
        parentTarget.parent.mkdir(parents=True,exist_ok=True)
        if parentTarget.exists():assert sha(parentTarget)==sha(parent)
        else:shutil.copyfile(parent,parentTarget)
    licenses=[{'name':name(item,'name'),'url':name(item,'url')} for item in licenseDoc.findall('m:licenses/m:license',ns)]
    if not licenses:
        missing.append(coordinate+' license');continue
    values=' '.join(item['name'] for item in licenses)
    if 'apache' in values.lower():
        spdx='Apache-2.0';noticeFiles=['licenses/Apache-2.0.txt']
    elif 'mit' in values.lower():
        spdx='MIT';noticeFiles=['licenses/MaterialKolor-MIT.txt'] if artifact['group']=='com.materialkolor' else []
        if not noticeFiles:missing.append(coordinate+' exact MIT copyright text')
    else:
        missing.append(coordinate+' unreviewed license '+values);continue
    authors=[name(item,'name') or name(item,'id') for item in licenseDoc.findall('m:developers/m:developer',ns)]
    row={
        'name':coordinate,'author':'; '.join(filter(None,authors)) or 'See upstream POM and preserved artifact notices',
        'url':name(doc,'url') or name(doc,'scm/url') or name(licenseDoc,'url'),'version':artifact['version'],
        'license':spdx,'pomLicenses':licenses,'licenseParent':parentEvidence,'modified':'Unmodified upstream AAR/JAR linked and transformed by the Android build; no upstream source patch.',
        'obligations':'Preserve applicable copyright, full license text and artifact NOTICE files. Project Apache-2.0 does not replace dependency licenses.',
        'redistribution':'allowed','redistributed':True,'scope':'bundled-runtime',
        'noticeFiles':noticeFiles,'artifact':artifact['file'],'sha256':artifact['sha256'],
        'pomSha256':artifact['pomSha256'],'upstreamBinaryRedistributionAssessed':True,
    }
    rows.append(row)
    if zipfile.is_zipfile(file):
        with zipfile.ZipFile(file) as archive:
            assert archive.testzip() is None,coordinate
            for entry in archive.infolist():
                if entry.is_dir():continue
                if entry.filename.startswith('jni/') and entry.filename.endswith('.so'):
                    native.append({'coordinate':coordinate,'path':'lib/'+entry.filename[4:],'sha256':hashlib.sha256(archive.read(entry)).hexdigest()})
                preserve_notice(coordinate,entry.filename,archive.read(entry))
                if file.suffix=='.aar' and (entry.filename=='classes.jar' or entry.filename.startswith('libs/') and entry.filename.endswith('.jar')):
                    with zipfile.ZipFile(BytesIO(archive.read(entry))) as nested:
                        for inner in nested.infolist():
                            if not inner.is_dir():
                                preserve_notice(coordinate,entry.filename+'/'+inner.filename,nested.read(inner))
if missing:raise SystemExit('Unresolved attribution: '+json.dumps(missing,ensure_ascii=False))
assert any(row['name']=='androidx.compose.material3:material3-android:1.4.0' for row in rows),'Material3 1.4.0 not actually selected'
assert not any('material3' in row['name'] and 'alpha' in row['version'] for row in rows),'unexpected alpha Material3'
items.extend(rows)
manifest.update({
    'reviewed':True,'reviewedAt':datetime.now().astimezone().isoformat(timespec='seconds'),
    'scope':'0.1.9 resolved release runtime libraries, external interfaces and separately installed build tools; historical build inputs retained.',
    'items':items,'resolvedRuntimeArtifactCount':len(rows),'nativeProvenance':native,'embeddedNotices':embedded,
    'runtimeInventorySha256':sha(INVENTORY),'upstreamBinaryRedistributionAssessed':True,
    'evidenceGaps':[
        'Historical standalone API35/API29 inputs retain their missing original download provenance; the official SDK37.0 revision2 ZIP used by 0.1.9 is a distinct recorded input.',
        'SDK and build-tool binaries are external and not distributed in the project APK; redistribution of those tools needs their complete separate component terms.',
        'The host-provided RxJava version and host distribution license remain unverified; no host binary is bundled.'
    ],
    'redistributionFieldMeaning':'bundled-runtime entries describe libraries shipped in the APK and their actual artifact hashes. compile-only, host-provided-runtime and build-tool entries are external and not shipped; allowed for those entries does not authorize shipping their binaries.'
})
(ROOT/'THIRD_PARTY.json').write_text(json.dumps(manifest,ensure_ascii=False,indent=2)+'\n')
header='''# 第三方依赖与许可\n\n0.1.9 实际链接 Kotlin、AndroidX Compose / Material 3 与 Miuix 运行库。下表来自已解析的 releaseRuntimeClasspath，不再把运行库记为仅视觉参考。原始 AAR/JAR 不作源码仓库附件；编译后的代码、资源及适用原生库随 APK 分发。\n\n完整运行库制品、POM、SHA-256、原生库来源和 NOTICE 对应关系见 [THIRD_PARTY.json](THIRD_PARTY.json)。Apache-2.0 全文保存在 [licenses/Apache-2.0.txt](licenses/Apache-2.0.txt)，MaterialKolor MIT 原文保存在 [licenses/MaterialKolor-MIT.txt](licenses/MaterialKolor-MIT.txt)，并随 APK 的 assets/licenses 收录；上游制品携带的许可和 NOTICE 原样保留。项目自身许可不覆盖依赖许可。\n\n## 随 APK 分发的运行库\n\n| 制品 | 许可 | 上游 |\n| --- | --- | --- |\n'''
text=header
for row in rows:
    text+=f"| `{row['name']}` | {row['license']} | [项目]({row['url']}) |\n"
text+='''\n上游运行库未作源码修改；Android 构建对其字节码和资源进行正常转换与合并。Miuix 0.9.4 的 API 仍由上游标记为实验性；本项目没有引入另需 API33 的 miuix-blur。AndroidX graphics-path 中的原生库属于运行依赖，具体 ABI、文件哈希和制品来源记录于清单，不作为自研 native 库。\n\n## 外部接口与工具\n\nlibxposed API 102.0.0 仅用于编译，运行实现由框架提供，不打包 API 类。Android 平台、JDK、Gradle、AGP、Kotlin 编译器、D8/R8、ARM AAPT2、zipalign、apksigner、Bash 和 Python 都只用于构建，不随 APK 分发。具体构建版本和来源见 [BUILDING.md](BUILDING.md) 及第三方 JSON 的工具条目。Gradle wrapper 自身若作为源码工程的一部分分发，需保留其 Apache-2.0 许可。\n\n早期 API35 桩、API29 资源制品和 D8 8.3.37 的原记录保留为历史输入；新 SDK35 r02 的完整 ZIP 不补写成历史制品的来源。SDK 和工具含多种组件许可，不统一概括为 Apache-2.0。\n\nRxJava 由宿主提供，通过反射使用，本模块未打包其实现；宿主中的实际版本未核实。\n\n## MaterialKolor\n\nMaterialKolor 5.0.1，Copyright (c) 2025 Jordon de Hoog，MIT License。完整许可来自上游 5.0.1 标签的 [LICENSE](https://github.com/jordond/MaterialKolor/blob/5.0.1/LICENSE)，随 APK 保留。\n\n## 番茄与小说内容\n\n番茄免费小说是独立的专有应用。本模块只引用互操作所需的名称和正常阅读会话，不包含宿主 APK、反编译源码、第三方下载器代码、小说正文或章节缓存。项目代码许可不授予宿主软件、商标或小说内容的权利。\n\n原创部分采用 [Apache-2.0](LICENSE)，Copyright 2026 caixukun6817；项目版权说明见 [NOTICE](NOTICE)。\n'''
(ROOT/'THIRD_PARTY_NOTICES.md').write_text(text)
credits='Third-party runtime libraries in Fanqie Download Panel 0.1.9\n\n'
for row in rows:
    credits+=row['name']+'\n'+row['author']+'\n'+row['url']+'\nLicense: '+row['license']+'\n\n'
credits+='MaterialKolor: Copyright (c) 2025 Jordon de Hoog. Full MIT terms: licenses/MaterialKolor-MIT.txt\nApache terms: licenses/Apache-2.0.txt\nUpstream notices: licenses/upstream/\n'
(ROOT/'app/src/main/assets/THIRD_PARTY_NOTICES.txt').write_text(credits)
(ROOT/'build/native-provenance.json').write_text(json.dumps(native,ensure_ascii=False,indent=2)+'\n')
print('RUNTIME_ATTRIBUTION_ARTIFACTS='+str(len(rows)))
print('NATIVE_PROVENANCE_FILES='+str(len(native)))
print('UPSTREAM_NOTICES_PRESERVED='+str(len(embedded)))
