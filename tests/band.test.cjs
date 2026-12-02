const fs=require('node:fs'),vm=require('node:vm'),assert=require('node:assert/strict'),path=require('node:path');
const root=path.join(__dirname,'..'),bandRoot=process.env.RIDEKIT_BAND_DIR||path.join(root,'band'),disk=new Map();let now=1806600000000,failWrite=false;
function device(){const widgets=[],timers=new Map(),sent=[],handles=new Map();let page,next=1,listener=null,kept=false,bright=false,vibrations=0;
const heart={current:128,event:{CURRENT:1},addEventListener(_e,fn){listener=fn},removeEventListener(){listener=null}};
const app={current:{}};const c={ArrayBuffer,Uint8Array,Uint16Array,DataView,Math,Number,Date:{now:()=>now},__$$hmAppManager$$__:{currentApp:app},DeviceRuntimeCore:{App:p=>p,Page:p=>(page=p)},
hmUI:{widget:{TEXT:1},align:{CENTER_H:1,CENTER_V:2},prop:{MORE:1},createWidget(type,props){const w={...props,type,setProperty(_p,x){Object.assign(this,x)}};widgets.push(w);return w;}},
hmApp:{setScreenKeep(v){kept=v}},hmSetting:{setBrightScreen(){bright=true},setBrightScreenCancel(){bright=false}},
hmSensor:{id:{HEART:1,VIBRATE:2},createSensor(id){return id===1?heart:{stop(){},start(){vibrations++}}}},
hmBle:{createConnect(fn){this.receive=fn},send(b,n){assert.equal(b.byteLength,n);sent.push(Buffer.from(b));return true},disConnect(){}},
timer:{createTimer(delay,repeat,cb){let id=next++;timers.set(id,{repeat,cb});return id},stopTimer(id){timers.delete(id)}},
hmFS:{O_RDONLY:0,O_WRONLY:1,O_CREAT:2,O_TRUNC:4,stat(name){return disk.has(name)?[{size:disk.get(name).length},0]:[{},-1]},open(name,flags){const id=next++;handles.set(id,name);if(flags&4)disk.set(name,Buffer.alloc(0));return id},write(id,b,offset,n){if(failWrite)return -1;disk.set(handles.get(id),Buffer.from(new Uint8Array(b,offset,n)));return 0},read(id,b,offset,n){new Uint8Array(b,offset,n).set(disk.get(handles.get(id)));return 0},close(id){handles.delete(id)}}};
vm.createContext(c);vm.runInContext(fs.readFileSync(path.join(bandRoot,'app.js'),'utf8'),c);vm.runInContext(fs.readFileSync(path.join(bandRoot,'page/index.js'),'utf8'),c);page.onInit();
return {app,widgets,sent,page,timers,receive(b){c.hmBle.receive(0,b.buffer.slice(b.byteOffset,b.byteOffset+b.length),b.length)},tick(){for(const t of [...timers.values()])if(t.repeat===1000)t.cb()},heart(){listener?.()},get kept(){return kept},get bright(){return bright},get vibrations(){return vibrations},get listeners(){return listener?1:0},get handles(){return handles.size},text(y){return widgets.find(w=>w.y===y)?.text}};}
const fixture=fs.readFileSync(process.argv[2]||path.join(root,'../../work/band-frame.bin'));
let d=device();assert(d.kept);assert.equal(d.text(85),'--');d.receive(fixture);assert.equal(d.text(85),'24.6');assert.equal(d.text(286),'12.48');assert.equal(d.text(363),'00:30:45');assert.equal(d.app.ridekit.snapshot.cadence,65535);assert(d.bright);assert.equal(d.vibrations,1);d.heart();assert.equal(d.text(187),'128');
const ack=d.sent.find(b=>b.length===40);assert(ack);assert.equal(ack.readUInt32LE(16),0x32304152);assert.equal(ack.readUInt32LE(24),7);assert.equal(ack.readUInt32LE(32),0x76543210);
d.receive(fixture);assert.equal(d.vibrations,1);now+=9000;d.tick();assert.equal(d.text(85),'--');assert(d.text(405).includes('过期'));assert(!d.bright);assert.equal(d.text(363),'00:30:45');
d.page.onDestroy();assert.equal(d.timers.size,0);assert.equal(d.listeners,0);assert.equal(d.handles,0);
d=device();assert.equal(d.text(286),'12.48');assert.equal(d.text(363),'00:30:45');assert.equal(d.text(85),'--');assert.equal(d.app.ridekit.received,0);
let fresh=Buffer.from(fixture);fresh.writeUInt32LE(8,24);fresh.writeUInt32LE(now/1000,28);fresh.writeUInt32LE(1854,32);fresh.writeUInt8(2,44);d.receive(fresh);assert.equal(d.text(85),'0.0');assert.equal(d.text(28),'已暂停');now+=1000;d.tick();assert.equal(d.text(363),'00:30:54');
const old=d.app.ridekit.snapshot;let malformed=Buffer.from(fresh);malformed.writeUInt32LE(4000000000,32);d.receive(malformed);assert.equal(d.app.ridekit.snapshot,old);
failWrite=true;d.app.ridekit.save(true);assert(d.app.ridekit.storageError);failWrite=false;d.page.onDestroy();
// Corrupt newest slot: previous valid snapshot must survive instead of resetting.
const name=d.app.ridekit.generation%2?'ride-a.json':'ride-b.json';disk.set(name,Buffer.from('corrupt'));d=device();assert(d.app.ridekit.snapshot);assert.equal(d.app.ridekit.snapshot.distance,12480);
for(const w of d.widgets){assert(w.x>=0&&w.x+w.w<=192);assert(w.y>=0&&w.y+w.h<=490);assert.equal(w.type,1,'display-only screen');}
d.page.onDestroy();console.log('Band: Java→JS→ACK, six metrics, alert deduplication, stale data, paused time, screen keep, cold restart, corrupt-file fallback and cleanup passed');
