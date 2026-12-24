#!/usr/bin/env python3
"""Ship source, readme, tests and licensed offline runtime assets only; no signing material."""
from pathlib import Path
import zipfile
base=Path(__file__).resolve().parents[1]
dist=base/'dist';dist.mkdir(exist_ok=True)
target=dist/'College-Plus-1.7-source.zip'
files=[base/x for x in ('BUILD.md','.gitignore','settings.gradle','build.gradle','app/build.gradle')]
files+=list((base/'app/libs').glob('*.jar'))
files += [p for rel in ('app/src','tests') for p in (base/rel).rglob('*') if p.is_file()]
files += [p for p in (base/'tools').iterdir() if p.is_file() and p.suffix in ('.sh','.py')]
reject={'.gguf','.safetensors','.bin','.ggml','.wav','.mp3','.pcm','.flac','.m4a','.ckpt','.apk','.jks','.p12','.keystore','.pass','.pyc','.class','.onnx','.tflite','.o','.a'}
excluded_dirs={'out','dist','build','.git','.gradle','.idea','__pycache__','.cxx','ndk','llama-subproject','whisper-subproject','whisper.cpp','CMakeFiles'}
files=[p for p in files if not (set(p.relative_to(base).parts)&excluded_dirs) and p.suffix.lower() not in reject and 'owner-pass' not in p.name.lower()]
with zipfile.ZipFile(target,'w',zipfile.ZIP_DEFLATED,compresslevel=9) as z:
    for p in sorted(set(files)):
        assert not p.is_symlink() and p.suffix.lower() not in ('.p12','.jks','.pass','.keystore')
        z.write(p,'College/'+str(p.relative_to(base)))
with zipfile.ZipFile(target) as z:
    assert z.testzip() is None
    n=z.namelist()
    assert len(set(x.lower() for x in n))==len(n)
    assert 'College/app/src/main/cpp/college_ai.cpp' in n and 'College/tools/build-local-ai.sh' in n
    for required in ('app/src/main/cpp/whisper/college_speech.cpp','app/src/main/cpp/whisper/CMakeLists.txt','app/src/main/cpp/whisper/exports.map','app/src/main/java/com/toha/college/LocalSpeech.java','app/src/main/java/com/toha/college/VoiceModels.java','app/src/main/java/com/toha/college/LectureActivity.java','tools/build-local-speech.sh','app/src/main/assets/licenses/WHISPER_MODELS.txt'):
        assert 'College/'+required in n,required
    for abi in ('arm64-v8a','x86_64'):
        assert 'College/app/src/main/jniLibs/'+abi+'/libcollege_speech.so' in n
    assert all(not ('owner-pass' in x or 'signing-dir' in x or x.endswith(('.p12','.gguf','.apk'))) for x in n)
print(target, target.stat().st_size, 'bytes;',len(files),'source files')
