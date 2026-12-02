"""Build using the exact ZMake source archive included with the source delivery."""
from pathlib import Path
import hashlib,logging,sys,zipfile,shutil
root=Path(__file__).resolve().parent
archive=root/'vendor/zmake-source.zip'
expected='8fc93324309e42820fb7db84a2efc9f3091f4941870e0603f387ba45757ae26f'
if hashlib.sha256(archive.read_bytes()).hexdigest()!=expected:raise ValueError('ZMake archive checksum mismatch')
tools=root/'toolchain'
tools.mkdir(exist_ok=True)
with zipfile.ZipFile(archive) as z:z.extractall(tools)
sys.path.insert(0,str(tools/'zmake-master'))
from zmake.context import ZMakeContext
logging.basicConfig(level=logging.INFO)
ZMakeContext(root/'band').process_project()
(root/'dist').mkdir(exist_ok=True)
shutil.copy2(root/'band/dist/band.bin',root/'dist/RideKit-Band7-0.2.0-test.bin')
print(root/'dist/RideKit-Band7-0.2.0-test.bin')
