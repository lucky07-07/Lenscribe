"""Append aligned, hash-pinned on-device models to the AGP release. No network."""
from pathlib import Path
import hashlib,json,sys,shutil,struct,zipfile
from zipfile import ZipFile,ZipInfo,ZIP_DEFLATED,ZIP_STORED

output=Path(sys.argv[1])
stage=output.parent
stage.mkdir(parents=True,exist_ok=True)
index={m["file"]:m for m in json.loads(Path("models/manifest.json").read_text())}
names=list(index)
base=Path("mobile/build/outputs/apk/release/Lenscribe-release-unsigned.apk")
with ZipFile(base) as z:
    assert z.testzip() is None
    assert {p for p in z.namelist() if p.startswith("lib/")}=={"lib/arm64-v8a/libandroidx.graphics.path.so"}
    assert any(b"Lin/brecall/Studio;" in z.read(p) for p in z.namelist() if p.endswith(".dex"))
shutil.copyfile(base,output)
def resolve(name):
    src=Path("models/weights")/name
    if not src.is_file():
        raise FileNotFoundError(f"{src} is missing. Run scripts/download_models.py first.")
    return src

def store(z,src,name):
    row=index[name]
    info=ZipInfo.from_file(src,"assets/models/"+name)
    info.compress_type=ZIP_STORED
    align=16384 if name.endswith(".gguf") else 4
    offset=z.fp.tell()+30+len(info.filename)
    if offset%align:
        n=(-(offset+4))%align
        info.extra=struct.pack("<HH",65535,n)+bytes(n)
    sha=hashlib.sha256()
    with src.open("rb") as data,z.open(info,"w") as dest:
        for chunk in iter(lambda:data.read(1024*1024),b""):
            sha.update(chunk);dest.write(chunk)
    if info.file_size!=row["size"] or sha.hexdigest()!=row["sha256"]:raise ValueError(name)
    return f"{name} {info.file_size} {sha.hexdigest()}"

with ZipFile(output,"a",compression=ZIP_DEFLATED,compresslevel=5) as z:
    for name in ["speech","reason","sherpa-onnx-c-api","onnxruntime"]:
        src=Path("build/libs")/("lib"+name+".so")
        z.write(src,"lib/arm64-v8a/"+src.name)
    for name in ["events.txt","events.gbnf","summary.txt","original.txt"]:
        z.write(Path("prompts")/name,"assets/"+name)
    for f in sorted(Path("licenses").glob("*.txt")):z.write(f,"assets/licenses/"+f.name)
    rows=[store(z,resolve(name),name) for name in names]
    z.writestr("assets/profile","\n".join(rows))
    assert len(z.namelist())==len(set(z.namelist()))
    print("Verified payload",len(rows),"files",len(z.namelist()),"total entries")
