"""Resumable, integrity-checked downloads for large public release files."""
import concurrent.futures as cf, hashlib, pathlib, subprocess, time, sys, os
from pathlib import Path

def digest(file, expected):
    with open(file,'rb') as f:
        return hashlib.file_digest(f, 'sha1' if len(expected)==40 else 'sha256').hexdigest()

def fetch(url, dest, size, checksum, workers=5, block=16*1024*1024):
    dest = Path(dest)
    dest.parent.mkdir(parents=True, exist_ok=True)
    if dest.exists() and dest.stat().st_size == size and digest(dest,checksum)==checksum:
        print('Verified', dest, flush=True)
        return
    parts = dest.with_suffix(dest.suffix+'.parts')
    parts.mkdir(exist_ok=True)
    if dest.exists() and dest.stat().st_size < size:
        with dest.open('rb') as src:
            for i in range(dest.stat().st_size//block):
                (parts/str(i)).write_bytes(src.read(block))
    def download(i):
        target = parts / str(i)
        start = i*block
        end = min(size,start+block)-1
        for n in range(5):
            if target.exists() and target.stat().st_size==end-start+1:
                return target
            tmp = target.with_suffix('.partial')
            res = subprocess.run(['curl','--fail','--silent','--show-error','--location','--max-time','580',
                '--range',f'{start}-{end}','--output',str(tmp),url])
            if res.returncode==0 and tmp.stat().st_size==end-start+1:
                tmp.replace(target)
                print(dest.name, i+1,'/',(size+block-1)//block,flush=True)
                return target
            time.sleep(2**n)
        raise RuntimeError(f'Failed to download {url} block {i}')
    with cf.ThreadPoolExecutor(workers) as pool:
        files=list(pool.map(download,range((size+block-1)//block)))
    combined = parts / 'assembled'
    with combined.open('wb') as out:
        for f in files: out.write(f.read_bytes())
    if digest(combined,checksum) != checksum:
        raise ValueError(f'Checksum mismatch for {dest}. Check server range handling and clear {parts} before retry.')
    combined.replace(dest)
    for f in files: f.unlink()
    parts.rmdir()
    print('Verified',dest,flush=True)

if __name__=='__main__': fetch(sys.argv[1],sys.argv[2],int(sys.argv[3]),sys.argv[4])

