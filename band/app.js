/* RideKit 0.2: phone-owned ride state, read-only wearable display. */
(() => {
  var app=__$$hmAppManager$$__.currentApp;
  var r={snapshot:null,received:0,heart:-1,heartAt:0,storageError:false,linkError:'',generation:0,lastSaved:0,opened:false,onChange:null};
  var APP=198122601,heart=null,listener=null;
  function checksum(s){var h=2166136261;for(var i=0;i<s.length;i++){h^=s.charCodeAt(i);h=Math.imul(h,16777619);}return h>>>0;}
  function read(name){var fd=null;try{var st=hmFS.stat(name);if(st[1]!==0||st[0].size<2||st[0].size>8192||st[0].size%2)return null;var data=new Uint16Array(st[0].size/2);fd=hmFS.open(name,hmFS.O_RDONLY);var n=hmFS.read(fd,data.buffer,0,data.byteLength);if(n!==0&&n!==data.byteLength)return null;var obj=JSON.parse(String.fromCharCode.apply(null,data));if(checksum(obj.data)!==obj.hash)return null;return {generation:obj.generation,snapshot:JSON.parse(obj.data)};}catch(e){return null;}finally{if(fd!==null)try{hmFS.close(fd);}catch(e){}}}
  function valid(s){return s&&s.v===2&&Number.isFinite(s.session)&&Number.isFinite(s.seq)&&Number.isFinite(s.nonce)&&Number.isFinite(s.unix)&&Number.isFinite(s.elapsed)&&s.elapsed>=0&&s.elapsed<=604800&&Number.isFinite(s.distance)&&s.distance>=0&&s.distance<=10000000&&Number.isFinite(s.speed)&&s.speed>=0&&s.speed<=250&&Number.isFinite(s.average)&&s.average>=0&&s.average<=250&&[0,1,2,3].indexOf(s.state)>=0;}
  r.load=function(){var a=read('ride-a.json'),b=read('ride-b.json');if(a&&!valid(a.snapshot))a=null;if(b&&!valid(b.snapshot))b=null;var best=a&&b?(a.generation>b.generation?a:b):(a||b);if(best){r.snapshot=best.snapshot;r.generation=best.generation;}r.received=0;};
  r.save=function(force){if(!r.snapshot||(!force&&Date.now()-r.lastSaved<5000))return;var fd=null;try{var generation=r.generation+1,s=JSON.stringify(r.snapshot),out=JSON.stringify({generation:generation,data:s,hash:checksum(s)}),u=new Uint16Array(out.length);for(var i=0;i<out.length;i++)u[i]=out.charCodeAt(i);fd=hmFS.open(generation%2?'ride-a.json':'ride-b.json',hmFS.O_WRONLY|hmFS.O_CREAT|hmFS.O_TRUNC);var written=hmFS.write(fd,u.buffer,0,u.byteLength);if(written!==0&&written!==u.byteLength)throw Error('write failed');r.generation=generation;r.lastSaved=Date.now();r.storageError=false;}catch(e){r.storageError=true;}finally{if(fd!==null)try{hmFS.close(fd);}catch(e){}}};
  function envelope(type,payload){var out=new Uint8Array(16+payload.byteLength),v=new DataView(out.buffer);v.setUint8(0,1);v.setUint8(1,1);v.setUint16(2,type,true);v.setUint16(4,20,true);v.setUint16(6,20,true);v.setUint32(8,APP,true);out.set(new Uint8Array(payload),16);return out.buffer;}
  r.send=function(type,payload){try{var b=envelope(type,payload);hmBle.send(b,b.byteLength);}catch(e){r.linkError='发送失败，等待连接';}};
  r.hello=function(){r.send(1,new Uint8Array([1]).buffer);};
  function ack(s){var b=new ArrayBuffer(24),v=new DataView(b);v.setUint32(0,0x32304152,true);v.setUint32(4,s.session,true);v.setUint32(8,s.seq,true);v.setUint32(12,s.unix,true);v.setUint32(16,s.nonce,true);v.setUint16(20,r.heart>0&&Date.now()-r.heartAt<15000?r.heart:65535,true);r.send(4,b);}
  r.receive=function(index,raw,size){try{
    var bytes=raw instanceof ArrayBuffer?new Uint8Array(raw):new Uint8Array(raw.buffer,raw.byteOffset||0,raw.byteLength);if(size!==bytes.byteLength||size<16||size>512)return;var v=new DataView(bytes.buffer,bytes.byteOffset,bytes.byteLength);
    if(v.getUint8(0)!==1||v.getUint8(1)!==1||v.getUint32(8,true)!==APP)return;var type=v.getUint16(2,true);if(type===1)return;if(type!==4||size<68||v.getUint32(16,true)!==0x32304b52)return;
    var p=16,len=v.getUint8(p+45);if(len>48||size!==68+len*2)return;
    var s={v:2,session:v.getUint32(p+4,true),seq:v.getUint32(p+8,true),unix:v.getUint32(p+12,true),elapsed:v.getUint32(p+16,true),distance:v.getUint32(p+20,true),speed:v.getUint16(p+24,true)/100,average:v.getUint16(p+26,true)/100,state:v.getUint8(p+28),gps:v.getUint8(p+29)===1,age:v.getUint16(p+30,true),accuracy:v.getUint16(p+32,true),cadence:v.getUint16(p+34,true),alertId:v.getUint32(p+36,true),expiry:v.getUint32(p+40,true),kind:v.getUint8(p+44),nonce:v.getUint32(p+48,true),text:''};
    for(var i=0;i<len;i++)s.text+=String.fromCharCode(v.getUint16(p+52+i*2,true));if(!valid(s))return;
    if(Math.abs(Date.now()/1000-s.unix)>15){r.linkError='数据延迟或设备时间不一致';return;}
    var old=r.snapshot;if(old&&s.unix<old.unix)return;if(old&&old.session===s.session&&old.nonce===s.nonce&&s.seq<=old.seq){if(s.seq===old.seq)ack(s);return;}
    r.snapshot=s;r.received=Math.min(Date.now(),s.unix*1000);r.linkError='';r.measure(s.state===1||s.state===2);r.save(!old||old.session!==s.session||old.state!==s.state);ack(s);if(r.onChange)r.onChange();
  }catch(e){r.linkError='收到无效数据';}};
  r.measure=function(enable){if(!heart)return;if(enable&&!listener){listener=function(){var value=heart.current;r.heart=value>0&&value<=250?value:-1;r.heartAt=Date.now();if(r.onChange)r.onChange();};try{heart.addEventListener(heart.event.CURRENT,listener);}catch(e){listener=null;}}else if(!enable&&listener){try{heart.removeEventListener(heart.event.CURRENT,listener);}catch(e){}listener=null;r.heart=-1;}};
  r.start=function(){if(r.opened)return;r.opened=true;r.load();try{heart=hmSensor.createSensor(hmSensor.id.HEART);}catch(e){}if(r.snapshot)r.measure(r.snapshot.state===1||r.snapshot.state===2);try{hmApp.setScreenKeep(true);}catch(e){}try{hmBle.createConnect(r.receive);r.hello();}catch(e){r.linkError='固件不支持应用通信';}};
  r.stop=function(){if(!r.opened)return;r.save(true);r.measure(false);try{hmBle.disConnect();}catch(e){}r.received=0;r.opened=false;r.onChange=null;};
  app.ridekit=r;
  app.app=DeviceRuntimeCore.App({globalData:{ridekit:r},onCreate:function(){},onDestroy:function(){r.stop();}});
})();
