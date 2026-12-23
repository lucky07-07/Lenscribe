"""Local synthetic & public speech only. Produce fixtures in build, never in assets."""
from pathlib import Path
import sys, re, wave
out=Path('build/host30')
out.mkdir(parents=True,exist_ok=True)
rows=[x.split('\t') for x in Path('tests/meeting.tsv').read_text(encoding='utf8').splitlines()]
t=Path('.tools/tts')
sys.path[:0]=[str(t/'site'),str(t/'deps')]
import numpy as np, onnxruntime as ort
from kokoro_onnx import Kokoro
opts=ort.SessionOptions()
opts.intra_op_num_threads=3
opts.log_severity_level=3
k=Kokoro.from_session(ort.InferenceSession(str(t/'kokoro-v1.0.onnx'),sess_options=opts,providers=['CPUExecutionProvider']),str(t/'voices-v1.0.bin'))
meeting=[]
for i,(who,lang,speech) in enumerate(rows):
    if lang=='roman': continue
    spoken=speech.replace('15','fifteen').replace('12','twelve').replace('3','three')
    parts=re.findall(r"[\u0900-\u097f][\u0900-\u097f\s,.?!]*|[A-Za-z][A-Za-z\s,.!?'-]*",spoken)
    ph=' '.join(k.tokenizer.phonemize(x.strip().replace('।','.'),lang='hi' if ord(x[0])>128 else 'en-us') for x in parts)
    wav,sr=k.create(ph,voice=['hm_omega','hf_alpha','hf_beta'][int(who)-1],speed=.95,is_phonemes=True)
    audio=np.interp(np.arange(0,len(wav),sr/16000),np.arange(len(wav)),wav).astype('<f4')
    audio.tofile(out/(str(i)+'.f32'))
    meeting.extend([audio,np.zeros(8500)])
for name,arr in [('group',meeting),('interrupted',meeting[:5]),('long',meeting*16),('empty',[np.zeros(24000)])]:
    with wave.open(str(out/(name+'.wav')),'wb') as f:
        f.setparams((1,2,16000,0,'NONE','NONE'))
        for x in arr:f.writeframes((np.clip(x,-1,1)*32767).astype('<i2').tobytes())
    print(name,round(sum(map(len,arr))/16000,3))
