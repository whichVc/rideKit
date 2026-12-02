"""Build locally with existing Android SDK/JDK; all intermediates stay in --work.
No installation, no device modification. Signing key is never included in deliverables.
"""
import argparse, hashlib, json, os, shutil, subprocess, sys, zipfile
from pathlib import Path

p=argparse.ArgumentParser()
p.add_argument('--sdk',required=True);p.add_argument('--jdk',required=True)
p.add_argument('--work',required=True);p.add_argument('--output',required=True)
p.add_argument('--pydeps');args=p.parse_args()
root=Path(__file__).resolve().parent;work=Path(args.work).resolve();out=Path(args.output).resolve()
sdk=Path(args.sdk);jdk=Path(args.jdk);bt=sdk/'build-tools/35.0.0';android=sdk/'platforms/android-35/android.jar'
work.mkdir(parents=True,exist_ok=True);out.mkdir(parents=True,exist_ok=True)
env=os.environ.copy();env['JAVA_HOME']=str(jdk);env['PATH']=str(jdk/'bin')+os.pathsep+env.get('PATH','')
def run(*parts):
    subprocess.run([str(x) for x in parts],check=True,env=env)
classes=work/'classes';dex=work/'dex';classes.mkdir(exist_ok=True);dex.mkdir(exist_ok=True)
run(bt/'aapt2.exe','compile','--dir',root/'android/res','-o',work/'resources.zip')
run(bt/'aapt2.exe','link','-o',work/'unsigned.apk','--manifest',root/'android/AndroidManifest.xml','-I',android,work/'resources.zip')
run(jdk/'bin/javac.exe','-encoding','UTF-8','-source','8','-target','8','-classpath',android,'-d',classes,*sorted((root/'android/src').rglob('*.java')))
run(jdk/'bin/java.exe','-cp',bt/'lib/d8.jar','com.android.tools.r8.D8','--lib',android,'--min-api','30','--output',dex,*sorted(classes.rglob('*.class')))
with zipfile.ZipFile(work/'unsigned.apk','a',zipfile.ZIP_DEFLATED) as z:z.write(dex/'classes.dex','classes.dex')
run(bt/'zipalign.exe','-f','-p','4',work/'unsigned.apk',work/'aligned.apk')
key=work/'private/ridekit-development.p12';key.parent.mkdir(exist_ok=True)
if not key.exists():run(jdk/'bin/keytool.exe','-genkeypair','-keystore',key,'-storepass','ridekit-development','-keypass','ridekit-development','-alias','ridekit','-keyalg','RSA','-keysize','2048','-validity','3650','-dname','CN=RideKit Local Development')
apk=out/'RideKit-0.2.3-ble-handshake.apk'
run(jdk/'bin/java.exe','-jar',bt/'lib/apksigner.jar','sign','--ks',key,'--ks-key-alias','ridekit','--ks-pass','pass:ridekit-development','--out',apk,work/'aligned.apk')
run(jdk/'bin/java.exe','-jar',bt/'lib/apksigner.jar','verify','--verbose',apk)
archive=root/'vendor/zmake-source.zip'
if hashlib.sha256(archive.read_bytes()).hexdigest()!='8fc93324309e42820fb7db84a2efc9f3091f4941870e0603f387ba45757ae26f':raise ValueError('ZMake checksum mismatch')
with zipfile.ZipFile(archive) as z:z.extractall(work/'toolchain')
sys.path.insert(0,str(work/'toolchain/zmake-master'))
if args.pydeps:sys.path.insert(0,str(Path(args.pydeps).resolve()))
from zmake.context import ZMakeContext
band=work/'band';shutil.copytree(root/'band',band,dirs_exist_ok=True)
# ZMake cleans only this task-owned intermediate band/dist directory.
assert band.resolve().is_relative_to(work)
ZMakeContext(band).process_project()
binfile=out/'RideKit-Band7-0.2.0-test.bin';shutil.copy2(band/'dist/band.bin',binfile)
with zipfile.ZipFile(binfile) as z:
    config=json.loads(z.read('app.json'));assert config['app']['appId']==198122601
    packed=z.read('page/index.js').decode('utf-8').replace('\r','')
    original=(root/'band/page/index.js').read_text(encoding='utf-8').replace('\r','')
    assert original.strip() in packed  # ZMake adds its build header and normalizes line endings.
checksums={x.name:hashlib.sha256(x.read_bytes()).hexdigest() for x in [apk,binfile]}
(out/'checksums-0.2.0.json').write_text(json.dumps(checksums,indent=2)+'\n',encoding='utf-8')
print(json.dumps({'apk':str(apk),'band':str(binfile),'checksums':checksums},indent=2))
