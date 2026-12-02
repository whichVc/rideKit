"""Download pinned Linux build tools from Google and the Eclipse Maven artifact."""
import concurrent.futures
import hashlib
from pathlib import Path
import urllib.request
import zipfile

root=Path(__file__).resolve().parent/'toolchain'
root.mkdir(exist_ok=True)
items=[
    ('platform.zip','https://dl.google.com/android/repository/platform-35_r02.zip','sha1','0bb560a90a7a2cbd0dd8348224d518b638fe7949'),
    ('build-tools.zip','https://dl.google.com/android/repository/build-tools_r35_linux.zip','sha1','2cfaa0bbb2336e9ec18ed3ecea84fa2e2af607bc'),
    ('ecj.jar','https://repo.maven.apache.org/maven2/org/eclipse/jdt/ecj/3.40.0/ecj-3.40.0.jar','sha256','05cc22a24e7982970f63a405fc6c820bc80b806f27f3c5a6236fc475f8f7152b')
]
def fetch(item):
    name,url,algorithm,expected=item
    path=root/name
    if not path.exists() or hashlib.new(algorithm,path.read_bytes()).hexdigest()!=expected:
        with urllib.request.urlopen(url,timeout=180) as response: data=response.read()
        if hashlib.new(algorithm,data).hexdigest()!=expected: raise ValueError('Checksum mismatch: '+name)
        path.write_bytes(data)
    if name.endswith('.zip'):
        with zipfile.ZipFile(path) as archive: archive.extractall(root)
    print('Ready:',name,flush=True)
with concurrent.futures.ThreadPoolExecutor(max_workers=3) as pool:list(pool.map(fetch,items))
for name in ['aapt2','zipalign','apksigner','d8']:(root/'android-15'/name).chmod(0o755)
