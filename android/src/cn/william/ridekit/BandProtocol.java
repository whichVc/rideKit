package cn.william.ridekit;

import java.nio.*;
import java.util.*;

/** RideKit wire format. Zepp app envelope and Huami 2021 plaintext framing.
 * Only used after service discovery confirms endpoint 0xa0 is unencrypted.
 * Reference URLs and protocol notes are in PROTOCOL.txt. */
public final class BandProtocol {
    public static final int APP_ID=198122601, ENDPOINT=0xa0;
    public static boolean isHello(Message m) {
        if(m.endpoint!=ENDPOINT||m.body.length!=17)return false;
        ByteBuffer b=ByteBuffer.wrap(m.body).order(ByteOrder.LITTLE_ENDIAN);
        return b.get(0)==1&&b.get(1)==1&&b.getShort(2)==1&&b.getShort(4)==20&&b.getShort(6)==20
            &&b.getInt(8)==APP_ID&&b.getInt(12)==0&&b.get(16)==1;
    }
    public static byte[] app(int type,byte[] payload) {
        ByteBuffer b=ByteBuffer.allocate(16+payload.length).order(ByteOrder.LITTLE_ENDIAN);
        b.put((byte)1).put((byte)1).putShort((short)type).putShort((short)20).putShort((short)20).putInt(APP_ID).putInt(0).put(payload);
        return b.array();
    }
    public static byte[] frame(long session,long seq,long unix,long elapsed,double metres,double speed,double average,int state,boolean gps,int age,int accuracy,int cadence,long alertId,long expiry,int kind,String text,int nonce) {
        if(text==null)text="";if(text.length()>48)text=text.substring(0,48);
        ByteBuffer b=ByteBuffer.allocate(52+text.length()*2).order(ByteOrder.LITTLE_ENDIAN);
        b.put(new byte[]{82,75,48,50}).putInt((int)session).putInt((int)seq).putInt((int)unix).putInt((int)Math.max(0,elapsed)).putInt((int)Math.max(0,Math.min(4000000000L,Math.round(metres))));
        b.putShort((short)Math.max(0,Math.min(65534,Math.round(speed*100)))).putShort((short)Math.max(0,Math.min(65534,Math.round(average*100))));
        b.put((byte)state).put((byte)(gps?1:0)).putShort((short)Math.min(65535,Math.max(0,age))).putShort((short)accuracy).putShort((short)cadence).putInt((int)alertId).putInt((int)expiry).put((byte)kind).put((byte)text.length()).putShort((short)0).putInt(nonce);
        for(int i=0;i<text.length();i++)b.putChar(text.charAt(i));return b.array();
    }
    public static List<byte[]> chunks(int endpoint,byte[] body,int handle) {
        if(body.length<1||body.length>512)throw new IllegalArgumentException("frame length");
        List<byte[]> result=new ArrayList<>();int offset=0,part=0;
        while(offset<body.length){int header=part==0?11:5, count=Math.min(20-header,body.length-offset);ByteBuffer b=ByteBuffer.allocate(header+count).order(ByteOrder.LITTLE_ENDIAN);
            int flags=(part==0?1:0)|(offset+count==body.length?6:0);b.put((byte)3).put((byte)flags).put((byte)0).put((byte)handle).put((byte)part);
            if(part==0)b.putInt(body.length).putShort((short)endpoint);b.put(body,offset,count);result.add(b.array());offset+=count;part++;}
        return result;
    }
    public static String hex(byte[] data){StringBuilder s=new StringBuilder();for(byte v:data)s.append(String.format(Locale.ROOT,"%02x",v&255));return s.toString();}
    public static byte[] unhex(String s){if(s==null||s.length()>8192||s.length()%2!=0)throw new IllegalArgumentException();byte[] out=new byte[s.length()/2];for(int i=0;i<out.length;i++){int a=Character.digit(s.charAt(i*2),16),b=Character.digit(s.charAt(i*2+1),16);if(a<0||b<0)throw new IllegalArgumentException();out[i]=(byte)(a*16+b);}return out;}
    public static final class Message { public final int endpoint;public final byte[] body;Message(int e,byte[] b){endpoint=e;body=b;} }
    public static final class Decoder {
        static final class Partial{int endpoint,next,size;byte[] bytes;long at;}
        private final Map<Integer,Partial> pending=new HashMap<>();
        public Message accept(byte[] p,long now){
            pending.values().removeIf(v->now-v.at>4000);
            if(p.length<5||p[0]!=3||(p[1]&8)!=0||(p[1]&0x70)!=0)return null;
            int handle=p[3]&255,part=p[4]&255,offset=5;Partial a=pending.get(handle);
            if((p[1]&1)!=0){if(p.length<11||part!=0)return null;ByteBuffer b=ByteBuffer.wrap(p).order(ByteOrder.LITTLE_ENDIAN);int size=b.getInt(5);if(size<1||size>4096)return null;a=new Partial();a.bytes=new byte[size];a.endpoint=b.getShort(9)&65535;a.at=now;pending.put(handle,a);offset=11;}
            if(a==null||a.next!=part||a.size+p.length-offset>a.bytes.length){pending.remove(handle);return null;}
            System.arraycopy(p,offset,a.bytes,a.size,p.length-offset);a.size+=p.length-offset;a.next++;a.at=now;
            if((p[1]&2)==0)return null;pending.remove(handle);return a.size==a.bytes.length?new Message(a.endpoint,a.bytes):null;
        }
    }
}
