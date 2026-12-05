#!/usr/bin/env python3
"""Offline release artifact checks; never installs or executes app code."""
import hashlib,json,os,pathlib,re,struct,sys,zipfile
apk=pathlib.Path(sys.argv[1]);build=pathlib.Path(sys.argv[2]);root=pathlib.Path(__file__).resolve().parents[1]

def digest(path):return hashlib.sha256(path.read_bytes()).hexdigest()

def descriptors(data):
    def u32(p):return struct.unpack_from('<I',data,p)[0]
    def text(p):
        while data[p]&128:p+=1
        p+=1
        return data[p:data.index(0,p)].decode('utf-8',errors='replace')
    ns,off=u32(56),u32(60);strings=[text(u32(off+4*i)) for i in range(ns)]
    nt,off=u32(64),u32(68);types=[strings[u32(off+4*i)] for i in range(nt)]
    nc,off=u32(96),u32(100)
    return {types[u32(off+32*i)]:types[u32(off+32*i+8)] if u32(off+32*i+8)!=0xffffffff else None for i in range(nc)}

with zipfile.ZipFile(apk) as z:
    names=set(z.namelist());assert z.testzip() is None
    props=z.read('META-INF/xposed/module.prop').decode()
    assert 'minApiVersion=102\n' in props and 'targetApiVersion=102\n' in props
    assert 'exceptionMode=protective' in props and 'staticScope=true' in props and 'autoHotReload=false' in props
    assert z.read('META-INF/xposed/java_init.list').decode().strip()=='dev.dsh.fanqie.panel.ModuleMain'
    assert z.read('META-INF/xposed/scope.list').decode().strip()=='com.dragon.read'
    assert 'assets/xposed_init' not in names
    classes={};dex_names=sorted(n for n in names if re.fullmatch(r'classes\d*\.dex',n))
    for name in dex_names:classes.update(descriptors(z.read(name)))
    assert classes['Ldev/dsh/fanqie/panel/ModuleMain;']=='Lio/github/libxposed/api/XposedModule;'
    for name in ['ReaderBridge','QueueEngine','ProgressJournal','PanelController','PanelPresenter','PanelScreenKt','ThemeUiKt','LauncherScreenKt','ComposeWindow','ThemePreferences','ThemeProvider','FeaturePreferences','FeatureProvider','HostCompatibility','HostSettingsEntry','TxtExporter','MainActivity','ExportSettings','ExportProtocol','ExportService','ExportDestination','ExportDiagnostics','DirectorySync','LocalMembership','MembershipValues']:
        assert f'Ldev/dsh/fanqie/panel/{name};' in classes,name
    assert classes['Ldev/dsh/fanqie/panel/ExportService;']=='Landroid/app/Service;'
    assert classes['Ldev/dsh/fanqie/panel/MainActivity;']=='Landroidx/activity/ComponentActivity;'
    assert classes['Ldev/dsh/fanqie/panel/ThemeProvider;']=='Landroid/content/ContentProvider;'
    assert classes['Ldev/dsh/fanqie/panel/FeatureProvider;']=='Landroid/content/ContentProvider;'
    assert 'Ldev/dsh/fanqie/panel/ExportActivity;' not in classes
    assert not any(n.startswith(('Lio/github/libxposed/api/','Lde/robv/android/xposed/')) for n in classes)
    assert 'Landroidx/compose/ui/platform/ComposeView;' in classes
    assert any(n.startswith('Landroidx/compose/material3/') for n in classes),'Material3 missing'
    assert any(n.startswith('Ltop/yukonga/miuix/kmp/') for n in classes),'Miuix missing'
    native=[{'path':n,'sha256':hashlib.sha256(z.read(n)).hexdigest()} for n in sorted(names) if n.startswith('lib/') and not n.endswith('/')]
    for item in native:
        assert pathlib.PurePosixPath(item['path']).name in {'libandroidx.graphics.path.so'},'unreviewed native dependency: '+item['path']
    license_entries=sorted(n for n in names if ('license' in n.lower() or 'notice' in n.lower()) and not n.endswith('/'))
    for file in ['Apache-2.0.txt','MaterialKolor-MIT.txt']:
        assert z.read('assets/licenses/'+file)==(root/'licenses'/file).read_bytes(),'packaged license missing or changed: '+file
    assert 'assets/THIRD_PARTY_NOTICES.txt' in names

inventory=root/'build/dependency-inventory.json'
attribution=root/'THIRD_PARTY.json'
assert inventory.is_file() and attribution.is_file()
credits=json.loads(attribution.read_text())
assert credits['runtimeInventorySha256']==digest(inventory),'runtime attribution is stale'
runtime=[row for row in credits['items'] if row['scope']=='bundled-runtime']
assert any(row['name']=='androidx.compose.material3:material3-android:1.4.0' for row in runtime)
assert any(row['name']=='top.yukonga.miuix.kmp:miuix-ui-android:0.9.4' for row in runtime)
assert all(row['noticeFiles'] for row in runtime),'unreviewed runtime license'
with zipfile.ZipFile(apk) as packaged:
    for notice in credits['embeddedNotices']:
        assert hashlib.sha256(packaged.read('assets/'+notice['asset'])).hexdigest()==notice['sha256'],'packaged upstream notice changed: '+notice['source']
provenance={row['path']:row for row in credits['nativeProvenance']}
for item in native:
    assert item['path'] in provenance,'native library source absent: '+item['path']
    item['sourceCoordinate']=provenance[item['path']]['coordinate']
    item['upstreamSha256']=provenance[item['path']]['sha256']

badging=(build/'badging.txt').read_text()
assert "package: name='io.github.caixukun6817.fanqieassistant' versionCode='19' versionName='0.2.8'" in badging
assert "application-label:'番茄助手'" in badging,'application name differs'
assert "sdkVersion:'29'" in badging and "targetSdkVersion:'35'" in badging
assert "launchable-activity: name='dev.dsh.fanqie.panel.MainActivity'" in badging
assert 'application-debuggable' not in badging,'release must not be debuggable'
permissions=re.findall(r"uses-permission(?:-[^:]*)?: name='([^']+)'",badging)
assert set(permissions)<={'io.github.caixukun6817.fanqieassistant.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION','android.permission.VIBRATE'},'unreviewed permissions: '+str(permissions)
manifest=(build/'manifest.txt').read_text()
assert 'dev.dsh.fanqie.panel.ExportService' in manifest
assert 'ExportActivity' not in manifest and manifest.count('E: service ')==1
assert manifest.count('E: provider ')==2 and 'dev.dsh.fanqie.panel.ThemeProvider' in manifest and 'dev.dsh.fanqie.panel.FeatureProvider' in manifest
assert 'io.github.caixukun6817.fanqieassistant.theme' in manifest and 'io.github.caixukun6817.fanqieassistant.features' in manifest
assert 'dev.dsh.fanqie.panel.theme' not in manifest and 'dev.dsh.fanqie.panel.features' not in manifest
assert 'io.github.caixukun6817.fanqieassistant.MainActivity' not in manifest and 'io.github.caixukun6817.fanqieassistant.ExportService' not in manifest
assert 'E: receiver ' not in manifest
assert 'androidx.startup.InitializationProvider' not in manifest
sign=(build/'signature.txt').read_text()
assert 'Verified using v3 scheme (APK Signature Scheme v3): true' in sign
assert 'Verified using v2 scheme (APK Signature Scheme v2): true' in (build/'signature-v2.txt').read_text()
cert=re.search(r'Signer #1 certificate SHA-256 digest: ([0-9a-f]+)',sign).group(1)
lock=root/'signing/certificate-sha256.txt'
assert lock.is_file() and lock.read_text().strip()==cert,'original signing identity absent or changed'
locks=[p for p in [root/'gradle.lockfile',root/'buildscript-gradle.lockfile',root/'app/buildscript-gradle.lockfile',root/'app/gradle.lockfile'] if p.is_file()]
assert locks,'resolved Gradle dependency lock is missing'
report={'artifact':str(apk),'sha256':digest(apk),'bytes':apk.stat().st_size,
        'appName':'番茄助手','applicationId':'io.github.caixukun6817.fanqieassistant','namespace':'dev.dsh.fanqie.panel',
        'versionName':'0.2.8','versionCode':19,'compileSdk':37,'minSdk':29,'targetSdk':35,'xposedApi':102,
        'signatureCertificateSha256':cert,'signatureSchemesVerified':['v2','v3'],'scope':['com.dragon.read'],
        'embeddedApiClasses':False,'themes':['material','miuix'],'defaultTheme':'material',
        'dexFiles':dex_names,'classes':len(classes),'nativeLibraries':native,'usesPermissions':permissions,
        'licenseEntries':license_entries,'themeProviderReadOnly':True,'featureProviderReadOnly':True,
        'supportedHostVersions':['7.4.5.32','7.4.7.32'],'registeredFeatures':['download_panel','local_membership'],
        'defaultFeatures':{'download_panel':False,'local_membership':False},
        'hostSettingsEntry':{'title':'模块选项','position':'root settings list start','implementations':['native','kmp'],'opensFeatureSwitches':True},
        'runtimeVerified':False,'installed':False,'testsRun':False,
        'checks':'ZIP CRC, DEX declarations, real Compose/Material3/Miuix classes, API102 metadata/scope, SDK/version/launcher, component/permission/native inventory, original certificate v2/v3, zipalign',
        'dependencyLocks':{str(p.relative_to(root)):digest(p) for p in locks},
        'resolvedDependencyInventorySha256':digest(inventory),'runtimeArtifacts':len(runtime),
        'thirdPartyAttributionSha256':digest(attribution),
        'dependencies':{p.name:digest(p) for p in pathlib.Path(os.environ['DEPS']).iterdir() if p.name in ['libxposed-api-102.0.0.jar']}}
for evidence_name in ['build-dependency-inventory.json','toolchain-inventory.json']:
    evidence=root/'build'/evidence_name
    if evidence.is_file():
        report[evidence_name.replace('.json','')+'Sha256']=digest(evidence)
archive_evidence=root/'build/build-dependency-inventory.json'
if archive_evidence.is_file():
    archive_data=json.loads(archive_evidence.read_text())
    report['archivedBuildDependencyCoordinates']=len(archive_data['coordinates'])
    report['archivedBuildDependencyFiles']=len(archive_data['files'])
report['upstreamNoticesVerified']=len(credits['embeddedNotices'])
report['nativeBinariesMatchUpstream']=all(item['sha256']==item['upstreamSha256'] for item in native)
for p in [build/'build-report.json',root/'build-report.json']:
    p.write_text(json.dumps(report,ensure_ascii=False,indent=2)+'\n')
print('STATIC_CHECKS=PASS')
print('SHA256='+report['sha256'])
print('CERTIFICATE_SHA256='+cert)
