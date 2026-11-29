#!/usr/bin/env python3
"""Offline artifact checks only; not a substitute for device verification."""
import hashlib,json,os,pathlib,re,struct,sys,zipfile
apk=pathlib.Path(sys.argv[1]); build=pathlib.Path(sys.argv[2]);root=pathlib.Path(__file__).resolve().parents[1]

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
    names=set(z.namelist())
    assert z.testzip() is None
    props=z.read('META-INF/xposed/module.prop').decode()
    assert 'minApiVersion=102\n' in props and 'targetApiVersion=102\n' in props
    assert 'exceptionMode=protective' in props and 'staticScope=true' in props and 'autoHotReload=false' in props
    assert z.read('META-INF/xposed/java_init.list').decode().strip()=='dev.dsh.fanqie.panel.ModuleMain'
    assert z.read('META-INF/xposed/scope.list').decode().strip()=='com.dragon.read'
    assert 'assets/xposed_init' not in names
    classes={}
    for n in names:
        if re.fullmatch(r'classes\d*\.dex',n):classes.update(descriptors(z.read(n)))
    assert classes['Ldev/dsh/fanqie/panel/ModuleMain;']=='Lio/github/libxposed/api/XposedModule;'
    for name in ['ReaderBridge','QueueEngine','ProgressJournal','PanelController','TxtExporter','MainActivity','ExportSettings','ExportProtocol','ExportService','ExportDestination','ExportDiagnostics','DirectorySync','UiKit']:
        assert f'Ldev/dsh/fanqie/panel/{name};' in classes,name
    assert classes['Ldev/dsh/fanqie/panel/ExportService;']=='Landroid/app/Service;'
    assert classes['Ldev/dsh/fanqie/panel/PanelController$ContentScroll;']=='Landroid/widget/ScrollView;'
    assert 'Ldev/dsh/fanqie/panel/ExportActivity;' not in classes
    assert not any(n.startswith(('Lio/github/libxposed/api/','Lde/robv/android/xposed/')) for n in classes)
    assert not any(n.startswith('lib/') for n in names),'unexpected native code'

badging=(build/'badging.txt').read_text()
assert "package: name='dev.dsh.fanqie.panel' versionCode='9' versionName='0.1.8'" in badging
assert "sdkVersion:'29'" in badging and "targetSdkVersion:'35'" in badging
assert "launchable-activity: name='dev.dsh.fanqie.panel.MainActivity'" in badging
assert 'uses-permission' not in badging
manifest=(build/'manifest.txt').read_text()
assert 'dev.dsh.fanqie.panel.ExportService' in manifest or '.ExportService' in manifest
assert 'ExportActivity' not in manifest
assert manifest.count('E: service ')==1
assert not any('E: '+component+' ' in manifest for component in ['provider','receiver'])
sign=(build/'signature.txt').read_text()
assert 'Verified using v3 scheme (APK Signature Scheme v3): true' in sign
assert 'Verified using v2 scheme (APK Signature Scheme v2): true' in (build/'signature-v2.txt').read_text()
cert=re.search(r'Signer #1 certificate SHA-256 digest: ([0-9a-f]+)',sign).group(1)
lock=root/'signing/certificate-sha256.txt'
if lock.exists():assert lock.read_text().strip()==cert,'signing identity changed'
else:lock.write_text(cert+'\n')
report={'artifact':str(apk),'sha256':hashlib.sha256(apk.read_bytes()).hexdigest(),'bytes':apk.stat().st_size,
        'versionName':'0.1.8','versionCode':9,'minSdk':29,'targetSdk':35,'xposedApi':102,
        'signatureCertificateSha256':cert,'signatureSchemesVerified':['v2','v3'],'scope':['com.dragon.read'],'embeddedApiClasses':False,
        'runtimeVerified':False,'installed':False,'testsRun':False,'checks':'ZIP, DEX declarations, metadata, scope, SDK, launcher, no permissions/native, zipalign and signature',
        'dependencies':{p.name:hashlib.sha256(p.read_bytes()).hexdigest() for p in pathlib.Path(os.environ['DEPS']).iterdir() if p.name in ['android.jar','framework-res-29.jar','libxposed-api-102.0.0.jar','r8.jar']}}
(build/'build-report.json').write_text(json.dumps(report,ensure_ascii=False,indent=2)+'\n')
(root/'build-report.json').write_text(json.dumps(report,ensure_ascii=False,indent=2)+'\n')
print('STATIC_CHECKS=PASS')
print('SHA256='+report['sha256'])
print('CERTIFICATE_SHA256='+cert)
