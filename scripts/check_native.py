"""Inspect the actual ARM64 shared objects, not source-level assumptions."""
import struct, pathlib, sys
libs={p.name for p in pathlib.Path('build/libs').glob('*.so')}
for name in sorted(libs):
    data=pathlib.Path('build/libs',name).read_bytes()
    assert data[:6]==b'\x7fELF\x02\x01' and struct.unpack_from('<H',data,18)[0]==183
    hdr=struct.unpack_from('<16sHHIQQQIHHHHHH',data)
    ph=[struct.unpack_from('<IIQQQQQQ',data,hdr[5]+i*hdr[9]) for i in range(hdr[10])]
    align=min(h[-1] for h in ph if h[0]==1)
    sh=[struct.unpack_from('<IIQQQQIIQQ',data,hdr[6]+i*hdr[11]) for i in range(hdr[12])]
    dynamic=next(x for x in sh if x[1]==6)
    start=sh[dynamic[6]][4]
    deps=[]
    for i in range(dynamic[4],dynamic[4]+dynamic[5],16):
        tag,value=struct.unpack_from('<QQ',data,i)
        if tag==1:deps.append(data[start+value:].split(b'\0',1)[0].decode())
    print(name,align,deps)
    assert align>=16384
    assert not(set(deps)-libs-{'libandroid.so','libz.so','liblog.so','libdl.so','libm.so','libc.so','libmediandk.so'})
    if name in ('libspeech.so','libreason.so'):
        symbols=['loadSpeech','freeSpeech','decode','embed','loadVoice','freeVoice','openStreamingFiles'] if name=='libspeech.so' else ['loadReason','loadReasonAsset','freeReason','run']
        if name=='libspeech.so' and '--routed' in sys.argv:
            symbols=['embed','loadVoice','freeVoice','openStreamingFiles','openHindiFiles','acceptStreaming','loadLanguage','identify','closeLanguage','openGate','detect']
            for obsolete in ('decode','loadSpeech','freeSpeech'):
                assert ('Java_in_brecall_Engine_'+obsolete+'\0').encode() not in data
        for sym in symbols: assert ('Java_in_brecall_Engine_'+sym+'\0').encode() in data,sym
