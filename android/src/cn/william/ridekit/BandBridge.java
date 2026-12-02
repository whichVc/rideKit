package cn.william.ridekit;

import android.content.*;
import android.os.*;
import android.util.Log;
import java.nio.*;
import java.security.SecureRandom;
import java.util.*;

/** Uses Gadgetbridge's opt-in BLE Intent API, without taking over pairing. */
public final class BandBridge {
    static final String TAG="RideKit.Band";
    static final String BASE="nodomain.freeyourgadget.gadgetbridge.ble_api.";
    static final String READ="00000017-0000-3512-2118-0009af100700",WRITE="00000016-0000-3512-2118-0009af100700";
    final RideService service;final Handler handler=new Handler(Looper.getMainLooper());final BandProtocol.Decoder decoder=new BandProtocol.Decoder();
    final int nonce=new SecureRandom().nextInt();String address,pkg;boolean allowed,blocked,busy,closed,registered;int handle=128;long seq,lastProbe,lastAck,lastSend;public int heart=-1;public String detail="尚未配置手环连接";
    final BleDiagnostics diagnostics=new BleDiagnostics();
    final BroadcastReceiver receiver=new BroadcastReceiver(){@Override public void onReceive(Context c,Intent i){
        if(closed||!address.equalsIgnoreCase(i.getStringExtra("EXTRA_DEVICE_ADDRESS"))){if(!closed)Log.d(TAG,"忽略回传(地址不符): "+i.getStringExtra("EXTRA_DEVICE_ADDRESS"));return;}
        diagnostics.broadcasts++;
        String uuid=i.getStringExtra("EXTRA_CHARACTERISTIC_UUID");if(uuid==null)uuid=i.getStringExtra("EXTRA_CHARACTERISTIC");if(!READ.equalsIgnoreCase(uuid)){Log.v(TAG,"回传特征非0017: "+uuid);return;}
        diagnostics.targetFrames++;
        try{byte[] raw=BandProtocol.unhex(i.getStringExtra("EXTRA_PAYLOAD"));if(raw.length>1&&raw[0]==3&&(raw[1]&8)!=0)diagnostics.encrypted++;BandProtocol.Message m=decoder.accept(raw,SystemClock.elapsedRealtime());if(m!=null){diagnostics.messages++;receive(m);}}catch(RuntimeException e){diagnostics.malformed++;Log.w(TAG,"回传解析失败: "+e);}
    }};
    BandBridge(RideService s){service=s;address=RideService.prefs(s).getString("band_address","");pkg=RideService.prefs(s).getString("band_package","nodomain.freeyourgadget.gadgetbridge");
        if(!address.matches("(?i)([0-9a-f]{2}:){5}[0-9a-f]{2}")){Log.w(TAG,"蓝牙地址无效，未注册回传接收器: \""+address+"\"");return;}
        IntentFilter f=new IntentFilter(BASE+"events.CHARACTERISTIC_CHANGED");if(Build.VERSION.SDK_INT>=33)s.registerReceiver(receiver,f,Context.RECEIVER_EXPORTED);else s.registerReceiver(receiver,f);registered=true;detail="等待 Gadgetbridge 通道检测";Log.d(TAG,"bridge 初始化 address="+address+" pkg="+pkg);
    }
    public String status(){long now=SystemClock.elapsedRealtime();String state=lastAck>0&&now-lastAck<8000?"手环已确认同步 · "+((now-lastAck)/1000)+" 秒前":!allowed&&!blocked&&diagnostics.firstProbe>=0?diagnostics.waiting(now):detail;return state+"\n"+diagnostics.counts();}
    public int heart(){return lastAck>0&&SystemClock.elapsedRealtime()-lastAck<8000?heart:-1;}
    void receive(BandProtocol.Message m){
        Log.d(TAG,"解码消息 endpoint=0x"+Integer.toHexString(m.endpoint)+" len="+m.body.length+" command="+(m.body.length==0?-1:m.body[0]&255));
        // Decoder only emits plaintext. A verified RideKit hello is direct endpoint evidence,
        // but never overrides an explicit incompatible service list or counts as a data ACK.
        if(!blocked&&BandProtocol.isHello(m)){
            allowed=true;detail="已收到手环握手，等待数据回执";
            Log.i(TAG,"RideKit 明文握手验证通过；启动数据通道");
            send(BandProtocol.ENDPOINT,BandProtocol.app(1,new byte[]{1}));return;
        }
        if(m.endpoint==0&&m.body.length>=3&&m.body[0]==4){ByteBuffer b=ByteBuffer.wrap(m.body).order(ByteOrder.LITTLE_ENDIAN);int count=b.getShort(1)&65535;if(count>500||3+count*3>m.body.length)return;
            for(int i=0;i<count;i++)if((b.getShort(3+i*3)&65535)==BandProtocol.ENDPOINT){allowed=m.body[5+i*3]==0;blocked=!allowed;detail=allowed?"通道可用，等待手环 RideKit 回执":"固件要求加密应用通道，此桥接不兼容";Log.i(TAG,"服务清单: 端点0x00a0 "+(allowed?"未加密(可用)":"要求加密(不兼容)"));return;}
            blocked=true;detail="固件未提供应用通道";Log.w(TAG,"服务清单未含端点 0x00a0 (共 "+count+" 项)");return;}
        if(m.endpoint!=BandProtocol.ENDPOINT||m.body.length<16)return;ByteBuffer b=ByteBuffer.wrap(m.body).order(ByteOrder.LITTLE_ENDIAN);
        if(b.get(0)!=1||b.get(1)!=1||b.getInt(8)!=BandProtocol.APP_ID)return;
        int type=b.getShort(2)&65535;if(type==1){if(allowed)send(BandProtocol.ENDPOINT,BandProtocol.app(1,new byte[]{1}));return;}
        if(type!=4||m.body.length!=40||b.getInt(16)!=0x32304152||b.getInt(32)!=nonce)return;
        long replySeq=b.getInt(24)&0xffffffffL,replyTime=b.getInt(28)&0xffffffffL;
        if((b.getInt(20)&0xffffffffL)!=service.sessionNumber()||replySeq!=seq||Math.abs(System.currentTimeMillis()/1000-replyTime)>10)return;
        lastAck=SystemClock.elapsedRealtime();heart=b.getShort(36)&65535;if(heart==65535)heart=-1;detail="手环连接中断，等待回执";Log.i(TAG,"收到有效回执 seq="+replySeq+" heart="+heart);
    }
    void tick(boolean force){
        if(closed||!registered||blocked||busy)return;long now=SystemClock.elapsedRealtime();
        if(!allowed){if(diagnostics.probes<3&&(diagnostics.firstProbe<0||now-lastProbe>=10000)){lastProbe=now;diagnostics.probe(now);Log.d(TAG,"发送服务探测 #"+diagnostics.probes);send(0,new byte[]{3});}return;}
        if(!force&&now-lastSend<2000)return;lastSend=now;seq++;
        long elapsed=service.elapsed(),age=service.lastFix==0?65535:Math.min(65535,(now-service.lastFix)/1000);
        byte[] payload=BandProtocol.frame(service.sessionNumber(),seq,System.currentTimeMillis()/1000,elapsed/1000,service.math.distance,service.speed(),elapsed>0?service.math.distance*3600/elapsed:0,service.finished?3:service.paused?2:1,service.lastFix>0&&age<=6,(int)age,service.accuracy,-1,service.alertId,service.alertUntil/1000,service.alertKind,service.alertUntil>System.currentTimeMillis()?service.alertText:"",nonce);
        send(BandProtocol.ENDPOINT,BandProtocol.app(4,payload));
    }
    void send(int endpoint,byte[] data){if(busy||closed){Log.d(TAG,"send 跳过 endpoint=0x"+Integer.toHexString(endpoint)+" busy="+busy+" closed="+closed);return;}busy=true;List<byte[]> frames=BandProtocol.chunks(endpoint,data,handle++&255);Log.d(TAG,"send endpoint=0x"+Integer.toHexString(endpoint)+" bytes="+data.length+" frames="+frames.size());sendPart(frames,0);}
    void sendPart(List<byte[]> frames,int index){if(closed){busy=false;return;}if(index==frames.size()){busy=false;return;}
        Intent i=new Intent(BASE+"commands.CHARACTERISTIC_WRITE").setPackage(pkg).putExtra("EXTRA_DEVICE_ADDRESS",address).putExtra("EXTRA_CHARACTERISTIC_UUID",WRITE).putExtra("EXTRA_PAYLOAD",BandProtocol.hex(frames.get(index)));
        service.sendOrderedBroadcast(i,null,new BroadcastReceiver(){@Override public void onReceive(Context c,Intent in){handler.postDelayed(()->sendPart(frames,index+1),25);}},handler,0,null,null);
    }
    void close(){closed=true;handler.removeCallbacksAndMessages(null);if(registered){service.unregisterReceiver(receiver);registered=false;}}
}
