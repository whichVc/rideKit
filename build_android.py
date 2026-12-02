"""Build with Google's downloaded SDK tools, no Gradle or third-party dependencies."""
from pathlib import Path
import subprocess, zipfile, shutil

root = Path(__file__).resolve().parent
sdk = root / 'toolchain'
tools = sdk / 'android-15'
android = sdk / 'android-35/android.jar'
out = root / 'build/android'
out.mkdir(parents=True, exist_ok=True)
(out/'classes').mkdir(exist_ok=True)
(out/'dex').mkdir(exist_ok=True)
(root/'dist').mkdir(exist_ok=True)
def run(*args):
    subprocess.run([str(x) for x in args], check=True)
run(tools/'aapt2', 'compile', '--dir', root/'android/res', '-o', out/'resources.zip')
run(tools/'aapt2', 'link', '-o', out/'unsigned.apk', '--manifest', root/'android/AndroidManifest.xml', '-I', android, out/'resources.zip')
sources = sorted((root/'android/src').rglob('*.java'))
run('java', '-jar', sdk/'ecj.jar', '-source', '8', '-target', '8', '-encoding', 'UTF-8', '-classpath', android, '-d', out/'classes', *sources)
run(tools/'d8', '--lib', android, '--min-api', '30', '--output', out/'dex', *sorted((out/'classes').rglob('*.class')))
with zipfile.ZipFile(out/'unsigned.apk','a',zipfile.ZIP_DEFLATED) as z:
    z.write(out/'dex/classes.dex','classes.dex')
run(tools/'zipalign','-f','-p','4',out/'unsigned.apk',out/'aligned.apk')
key=root/'private/ridekit-development.p12'
key.parent.mkdir(exist_ok=True)
if not key.exists():
    run('keytool','-genkeypair','-keystore',key,'-storepass','ridekit-development','-keypass','ridekit-development','-alias','ridekit','-keyalg','RSA','-keysize','2048','-validity','3650','-dname','CN=RideKit Local Development')
run(tools/'apksigner','sign','--ks',key,'--ks-key-alias','ridekit','--ks-pass','pass:ridekit-development','--out',root/'dist/RideKit-0.2.3-ble-handshake.apk',out/'aligned.apk')
run(tools/'apksigner','verify','--verbose',root/'dist/RideKit-0.2.3-ble-handshake.apk')
print(root/'dist/RideKit-0.2.3-ble-handshake.apk')
