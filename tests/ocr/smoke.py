"""Local OCR geometry/recognition regression, using synthetic pages and the Android app's language files."""
from pathlib import Path
import math, os, re, subprocess, tempfile
import numpy as np
from PIL import Image, ImageDraw, ImageFont
BASE=Path(__file__).resolve().parents[2]
LANG=BASE/'app/src/main/assets/ocr'
TEXT=["Колледж и наука", "На столе лежат учебники и тетради.", "Сначала запиши дату занятия.", "Затем проверь условие задачи.", "Ответ нужно объяснить своими словами.", "Физика изучает законы природы.", "Вопросы можно обсудить после лекции."]
def cer(a,b):
    a=' '.join(a.lower().split()); b=' '.join(b.lower().split());prev=list(range(len(b)+1))
    for i,x in enumerate(a,1):
        curr=[i]
        for j,y in enumerate(b,1):curr.append(min(prev[j]+1,curr[-1]+1,prev[j-1]+int(x!=y)))
        prev=curr
    return prev[-1]/len(a)
def recognize(f,psm):
    return subprocess.check_output(['tesseract',str(f),'stdout','--tessdata-dir',str(LANG),'-l','rus+eng','--psm',str(psm),'-c','user_defined_dpi=300'],stderr=subprocess.DEVNULL,text=True,env={**os.environ,'OMP_THREAD_LIMIT':'2'})
def make(kind):
    w,h=900,530;mask=Image.new('L',(w,h),0);d=ImageDraw.Draw(mask)
    font=ImageFont.truetype('/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf',25)
    for i,line in enumerate(TEXT): d.text((70,58+53*i),line,255,font=font)
    if kind!='clean':mask=mask.rotate(3.75 if kind=='dim' else -4.25,resample=Image.Resampling.BICUBIC)
    m=np.asarray(mask)/255;yy,xx=np.mgrid[0:h,0:w]
    if kind=='clean':out=249-210*m
    elif kind=='dark':out=26+13*(xx/w)+170*m
    else:
        rng=np.random.default_rng(42);paper=88+115*(xx/w)+15*np.sin(yy/135)
        out=paper-(29+15*(yy/h))*m+rng.normal(0,1.8,size=paper.shape)
    return np.clip(out,0,255).astype('uint8'),w,h
with tempfile.TemporaryDirectory() as t:
    temp=Path(t)
    subprocess.run(['java','-m','jdk.compiler/com.sun.tools.javac.Main','-d',str(temp),str(BASE/'app/src/main/java/com/toha/college/OcrPage.java'),str(BASE/'tests/ocr/OcrPrepareFixture.java')],check=True)
    for kind in ['clean','dim','dark']:
        p,w,h=make(kind);raw=temp/'page.gray';raw.write_bytes(p.tobytes());before=temp/'before.pgm';after=temp/'after.pgm';binary=temp/'binary.pgm'
        a=float(subprocess.check_output(['java','-cp',str(temp),'com.toha.college.OcrPrepareFixture',str(raw),str(w),str(h),str(before),str(after),str(binary)],text=True).splitlines()[-1])
        old=cer(' '.join(TEXT),recognize(before,3));new=cer(' '.join(TEXT),recognize(after,3));bi=cer(' '.join(TEXT),recognize(binary,6))
        print(f'{kind}: correction {a:+.2f} deg; CER old AUTO={old:.2%}, new primary AUTO={new:.2%}, threshold BLOCK={bi:.2%}',flush=True)
        assert new<=old+.025 and (kind!='clean' or abs(a)<.75)
        if kind!='clean':assert abs(a-(-3.75 if kind=='dim' else 4.25))<1.1 and new<.08
