#!/usr/bin/env python3
"""Check the exact independent package, launchable components, signature, permissions, offline AI & OCR assets."""
import os,re,subprocess,sys,zipfile,struct,hashlib
from pathlib import Path
root=Path(__file__).resolve().parents[1]
apk=Path(sys.argv[1]) if len(sys.argv)>1 else root/'dist'/'College-Plus-1.7.apk'
bt=Path(os.environ['ANDROID_HOME'])/'build-tools'/os.environ.get('BUILD_TOOLS_VERSION','35.0.0')
def run(tool,*args): return subprocess.check_output([str(bt/tool),*map(str,args)],text=True)
s=run('apksigner','verify','--verbose','--print-certs',apk)
assert re.search(r'v2 scheme.*: true',s) and re.search(r'v3 scheme.*: true',s) and 'Number of signers: 1' in s
assert 'Signer #1 certificate SHA-256 digest: 97277956a701fd5ce8eadbedc2770086c55afff3659ee132f912c4d51aeac3dd' in s, 'Wrong owner signing certificate'
run('zipalign','-c','-P','16','4',apk)
bad=run('aapt','dump','badging',apk)
assert "name='com.toha.college.next' versionCode='8' versionName='1.7'" in bad,bad
assert "application-label:'Колледж+'" in bad and "launchable-activity: name='com.toha.college.MainActivity'" in bad,bad
assert "sdkVersion:'26'" in bad and "targetSdkVersion:'35'" in bad
assert set(re.findall(r"^uses-permission: name='([^']+)'",bad,re.M))=={'android.permission.POST_NOTIFICATIONS','android.permission.RECEIVE_BOOT_COMPLETED','android.permission.INTERNET','android.permission.RECORD_AUDIO'}
man=run('aapt','dump','xmltree',apk,'AndroidManifest.xml')
assert re.search(r'android:usesCleartextTraffic\([^\n]*?\)=\(type 0x12\)0x0(?:$|\s)',man,re.M), man
assert re.search(r'android:allowBackup\([^\n]*?\)=\(type 0x12\)0x0(?:$|\s)',man,re.M), man
for component in ('MainActivity','FocusActivity','FocusReceiver','ExamPlannerActivity','SearchActivity','GradeReportsActivity','WidgetStudioActivity','CustomWidgetProvider','LectureActivity','AiActivity','BackupActivity','StudyActivity','ScanActivity','ScanPhotoProvider','ReminderReceiver','CollegeWidgets$Lessons','CollegeWidgets$Deadlines','CollegeWidgets$Countdown'):
    assert '"com.toha.college.'+component+'"' in man,component
assert man.count('="android.appwidget.provider"')==4
assert 'E: service ' not in man and 'E: service (' not in man,'unexpected background service'
nodes=re.split(r'(?m)^\s*E: (?:activity|service|receiver|provider) \(',man)
lect=[n for n in nodes if '"com.toha.college.LectureActivity"' in n]
assert len(lect)==1 and re.search(r'android:exported\([^\n]*?\)=\(type 0x12\)0x0(?:$|\s)',lect[0],re.M), 'lecture must be internal'
assert '"com.toha.college.next.scanphoto"' in man and '${applicationId}' not in man
for widget in ('lessons','deadlines','countdown','custom'):
    m=run('aapt','dump','xmltree',apk,f'res/xml/widget_{widget}_info.xml')
    for prop in ('initialLayout','resizeMode','minWidth','previewImage','updatePeriodMillis'):
        assert f'android:{prop}(' in m,(widget,prop)
# Regression guard: personal inputs must never get a network transport. Android TLS is
# used in the two finite, hash-pinned model catalogs only; this complements source review.
source=root/'app/src/main/java/com/toha/college'
network_apis=re.compile(r'\b(?:Https?URLConnection|WebView|DownloadManager|Socket|OkHttpClient|HttpClient|DatagramSocket)\b|\.openConnection\s*\(')
transports={p.name for p in source.glob('*.java') if network_apis.search(p.read_text())}
assert transports=={'AiModels.java','VoiceModels.java'}, ('review network surface',transports)
for name in transports:
    text=(source/name).read_text()
    assert re.findall(r'\.setRequestMethod\s*\(\s*"([^"]+)"',text)==['GET'],name
    assert '.getOutputStream(' not in text and not re.search(r'\.setDoOutput\(\s*true',text)
    assert 'setInstanceFollowRedirects(false)' in text and 'SHA-256' in text,name
assert {p.name for p in source.glob('*.java') if 'Manifest.permission.RECORD_AUDIO' in p.read_text()}=={'LectureActivity.java'}
with zipfile.ZipFile(apk) as z:
    assert z.testzip() is None
    assert len({n.lower() for n in z.namelist()})==len(z.namelist()),'case collision'
    notices={n for n in z.namelist() if n.startswith('assets/licenses/')}
    assert 'assets/licenses/NOTICE.txt' in notices and 'assets/licenses/QWEN_MODELS.txt' in notices and 'assets/licenses/WHISPER_MODELS.txt' in notices and 'assets/licenses/whisper-cpp-MIT.txt' in notices and len(notices)>=13
    assert not any(p.endswith(('.jks','.p12','.keystore','.pass')) for p in z.namelist())
    dex=b''.join(z.read(n) for n in z.namelist() if re.fullmatch(r'classes\d*\.dex',n))
    for component in ('MainActivity','FocusActivity','FocusReceiver','ExamPlannerActivity','SearchActivity','GradeReportsActivity','WidgetStudioActivity','CustomWidgetProvider','LectureActivity','AiActivity','AiModels','LocalAi','LocalSpeech','LectureAudio','VoiceModels','AiStudyPrompts','Store','Ui','ThemePrefs','CampusArt','ContourArt','WidgetCanvasEditor','FreeWidgetRenderer','OcrPage','WidgetDesign','GradeReports','GradeReportParser','GradeReportImport','GradeGridReader','ScheduleSeed','Schedule','BackupActivity','Tasks','Grades','Notes','SemesterCalc','ScanActivity','ScanPhotoProvider','StudyActivity','CollegeWidgets$Countdown','WidgetAgenda'):
        assert f'Lcom/toha/college/{component};'.encode() in dex,component
    assert {n for n in notices if n in {'assets/licenses/llama-cpp-MIT.txt','assets/licenses/android-ndk-NOTICE.txt'}} == {'assets/licenses/llama-cpp-MIT.txt','assets/licenses/android-ndk-NOTICE.txt'}
    assert not any(n.lower().endswith(('.gguf','.safetensors','.bin')) for n in z.namelist()),'Model weights should not be in the installer'
    for ln in ('rus','eng'):
        n='assets/ocr/'+ln+'.traineddata';assert len(z.read(n))>3_000_000 and z.read(n)==(root/'app/src/main'/n).read_bytes()
    for abi in ('armeabi-v7a','arm64-v8a','x86','x86_64'):
        needed=['libjpeg','libleptonica','libpngx','libtesseract']
        if abi in ('arm64-v8a','x86_64'): needed+=['libcollege_ai','libcollege_speech']
        assert set(n for n in z.namelist() if n.startswith('lib/'+abi+'/') and n.endswith('.so'))=={'lib/'+abi+'/'+l+'.so' for l in needed}, abi
        for lib in needed:
            n=f'lib/{abi}/{lib}.so';d=z.read(n);assert d[:4]==b'\x7fELF'
            assert d==(root/'app/src/main/jniLibs'/abi/(lib+'.so')).read_bytes()
            assert struct.unpack_from('<H',d,18)[0]=={'arm64-v8a':183,'armeabi-v7a':40,'x86_64':62,'x86':3}[abi],(abi,lib,'ELF arch')
            if lib in ('libcollege_ai','libcollege_speech'):
                so=str(root/'app/src/main/jniLibs'/abi/(lib+'.so'))
                dynamic=subprocess.check_output(['readelf','-dW',so],text=True)
                deps=set(re.findall(r'\(NEEDED\).*?\[(.*?)\]',dynamic)); assert 'libc.so' in deps and deps <= {'libc.so','libm.so','libdl.so','liblog.so','libandroid.so'},(abi,deps)
                sym=subprocess.check_output(['nm','-D','--defined-only',so],text=True); assert ('Java_com_toha_college_'+('LocalAi_' if lib=='libcollege_ai' else 'LocalSpeech_')) in sym or 'JNI_OnLoad' in sym,(abi,lib,'JNI exports')
            # ELF64 programs use >=16KB PT_LOAD alignment for Android 15/16KB devices.
            if abi in ('arm64-v8a','x86_64'):
                off=struct.unpack_from('<Q',d,32)[0];step,num=struct.unpack_from('<HH',d,54)
                aligns=[struct.unpack_from('<Q',d,off+i*step+48)[0] for i in range(num) if struct.unpack_from('<I',d,off+i*step)[0]==1]
                assert aligns and min(aligns)>=16384,(abi,lib,aligns)
print('PASS: v2/v3 signature, application ID, release/SDK, launch entrypoints, private HTTPS-only model downloads, 4 widgets, OCR models/16 ELF + 2 native AI and 2 native speech runtimes, ELF arch+16KB alignment, DEX & ZIP.')
