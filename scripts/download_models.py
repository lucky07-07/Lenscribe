import argparse,json,sys,tarfile,shutil
from pathlib import Path
if sys.flags.isolated:sys.path.insert(0,str(Path(__file__).resolve().parent))
from fetch import fetch,digest
root=Path(__file__).resolve().parents[1]
models={m['file']:m for m in json.loads((root/'models/manifest.json').read_text())}
parser=argparse.ArgumentParser()
parser.add_argument('files',nargs='*',default=list(models))
parser.add_argument('--check',action='store_true')
args=parser.parse_args()
names=[]
for name in args.files:
    if name=='stream':names.extend(n for n in models if 'archiveHash' in models[n])
    else:names.append(name)
for name in names:
    m=models[name]
    dest=root/'models/weights'/name
    if args.check:
        if not dest.exists() or dest.stat().st_size!=m['size'] or digest(dest,m['sha256'])!=m['sha256']:
            sys.exit(f'Invalid or missing {name}')
        print('Verified',name)
    elif 'archiveHash' in m:
        if dest.exists() and digest(dest,m['sha256'])==m['sha256']:continue
        archive=root/'.tools/stream.tar.bz2'
        fetch(m['url'],archive,m['archiveSize'],m['archiveHash'])
        dest.parent.mkdir(exist_ok=True)
        with tarfile.open(archive,'r|bz2') as tar:
            for member in tar:
                file=Path(member.name).name
                if not member.isfile() or file not in models or 'archiveHash' not in models[file]:continue
                with tar.extractfile(member) as src,(dest.parent/file).open('wb') as out:
                    shutil.copyfileobj(src,out,1024*1024)
                if digest(dest.parent/file,models[file]['sha256'])!=models[file]['sha256']:sys.exit('Damaged streaming model')
    else:
        fetch(m['url'],dest,m['size'],m['sha256'])
