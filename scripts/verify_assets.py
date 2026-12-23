"""Verify *local* entry offsets in the signed archive, where Android reads model bytes."""
import sys, struct, hashlib, json
from pathlib import Path
from zipfile import ZipFile, ZIP_STORED

def ranges(path):
    with ZipFile(path) as archive, open(path,'rb') as raw:
        rows=archive.read('assets/profile').decode('utf-8').splitlines()
        models={m['file']:m for m in json.loads((Path(__file__).resolve().parents[1]/'models/manifest.json').read_text())}
        entries=[x.filename for x in archive.infolist() if x.filename.startswith('assets/models/')]
        if sorted(entries)!=sorted('assets/models/'+r.split()[0] for r in rows):
            raise ValueError('Unexpected embedded model files')
        for line in rows:
            name,size,expected=line.split()
            if models[name]['sha256']!=expected or models[name]['size']!=int(size):
                raise ValueError('Unexpected model profile: '+name)
            info=archive.getinfo('assets/models/'+name)
            if info.compress_type!=ZIP_STORED or info.file_size!=int(size):
                raise ValueError('Model is compressed or wrong size: '+name)
            raw.seek(info.header_offset+26)
            start=info.header_offset+30+sum(struct.unpack('<HH',raw.read(4)))
            alignment=16384 if name.endswith('.gguf') else 4
            if start%alignment:
                raise ValueError(f'{name} offset {start} fails {alignment}-byte alignment')
            if name.endswith('.gguf'):
                raw.seek(start)
                if raw.read(4)!=b'GGUF':
                    raise ValueError('Bad GGUF magic')
            with archive.open(info) as embedded:
                if hashlib.file_digest(embedded,'sha256').hexdigest()!=expected:
                    raise ValueError('Invalid model bytes in signed APK: '+name)
            yield name,start,info.file_size

if __name__=='__main__':
    for row in list(ranges(sys.argv[1])):
        print(*row)
