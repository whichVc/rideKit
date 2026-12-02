"""Exercise the actual PowerShell installer using a fake ADB; no real device changes."""
from pathlib import Path
import os, subprocess, tempfile, shutil, json, hashlib
root=Path(__file__).resolve().parents[1]
pwsh=root/'toolchain/powershell/pwsh'
fake='''#!/usr/bin/env python3
import os,sys
a=sys.argv[1:]
if a==['start-server']:sys.exit(0)
if a==['devices']:
 print('List of devices attached\\nFAKEPHONE\\tdevice')
 if os.environ.get('RIDEKIT_TEST_MODE')=='multiple': print('SECOND\\tdevice')
 sys.exit(0)
if a[:2]!=['-s','FAKEPHONE']:print('Wrong device arguments: '+repr(a));sys.exit(2)
a=a[2:]
if a[:2]==['shell','getprop']:
 print({'ro.product.model':'Redmi K60 Ultra','ro.build.version.release':'14','ro.build.version.sdk':'34'}[a[2]])
elif a[:4]==['shell','pm','list','packages']:print('package:'+a[4])
elif a[:2]==['install','-r']:
 if os.environ.get('RIDEKIT_TEST_MODE')=='install_failure':print('Failure [INSTALL_FAILED_USER_RESTRICTED]');sys.exit(1)
 print('Success')
elif a[:3]==['shell','mkdir','-p']:pass
elif a[0]=='push':print('1 file pushed')
elif a[:3]==['shell','am','start']:print('Starting: Intent { cmp=cn.william.ridekit/.MainActivity }')
else:print('Unexpected arguments: '+repr(a));sys.exit(3)
'''
for mode in ['success','multiple','checksum','install_failure']:
 with tempfile.TemporaryDirectory(prefix='ridekit-installer-') as temp:
  folder=Path(temp);(folder/'platform-tools').mkdir()
  shutil.copy2(root/'windows/Install-RideKit.ps1',folder)
  adb=folder/'platform-tools/adb.exe';adb.write_text(fake);adb.chmod(0o755)
  hashes={}
  for name in ['RideKit-0.2.0-test.apk','RideKit-Band7-0.2.0-test.bin']:
   (folder/name).write_bytes(b'test fixture')
   hashes[name]=hashlib.sha256(b'test fixture').hexdigest()
  (folder/'checksums.json').write_text(json.dumps(hashes))
  if mode=='checksum':(folder/'RideKit-0.2.0-test.apk').write_bytes(b'changed')
  env=os.environ.copy();env['RIDEKIT_TEST_MODE']=mode
  r=subprocess.run([str(pwsh),'-NoLogo','-NoProfile','-File',str(folder/'Install-RideKit.ps1')],capture_output=True,text=True,env=env,timeout=20)
  expected='DONE: phone app installed' if mode=='success' else {'multiple':'More than one Android device','checksum':'Checksum mismatch','install_failure':'INSTALL_FAILED_USER_RESTRICTED'}[mode]
  assert expected in r.stdout,(mode,r.stdout,r.stderr)
  assert (r.returncode==0)==(mode=='success'),(mode,r.returncode)
  assert expected in (folder/'connection-report.txt').read_text(encoding='utf-8-sig')
  print('Installer mock:',mode,'passed')
