package cn.william.ridekit;
import java.nio.*;
import java.nio.file.*;
import java.util.*;
public class BandProtocolTest {
  static void check(boolean ok,String msg){if(!ok)throw new AssertionError(msg);}
  public static void main(String[] args)throws Exception{
    long now=1806600000L;
    byte[] hello=BandProtocol.app(1,new byte[]{1});
    check(BandProtocol.isHello(new BandProtocol.Message(0xa0,hello)),"valid RideKit hello");
    check(!BandProtocol.isHello(new BandProtocol.Message(0,hello)),"wrong endpoint hello");
    for(int index:new int[]{0,1,2,4,6,8,12,16}){byte[] bad=hello.clone();bad[index]^=1;check(!BandProtocol.isHello(new BandProtocol.Message(0xa0,bad)),"invalid hello field "+index);}
    check(!BandProtocol.isHello(new BandProtocol.Message(0xa0,Arrays.copyOf(hello,16))),"short hello");
    byte[] payload=BandProtocol.frame(123456789L,7,now,1845,12480,24.6,24.35,1,true,0,5,-1,1,now+12,1,"该补水了",0x76543210);
    byte[] app=BandProtocol.app(4,payload);List<byte[]> chunks=BandProtocol.chunks(0xa0,app,255);
    BandProtocol.Decoder d=new BandProtocol.Decoder();BandProtocol.Message out=null;
    for(byte[] p:chunks){check(p.length<=20,"default MTU");out=d.accept(p,100);}
    check(out!=null&&out.endpoint==0xa0&&Arrays.equals(out.body,app),"frame round trip");
    ByteBuffer b=ByteBuffer.wrap(app).order(ByteOrder.LITTLE_ENDIAN);check(b.getInt(8)==198122601,"app id");check(b.getInt(16)==0x32304b52,"wire magic");check((b.getShort(40)&65535)==2460,"speed unit");check((b.getShort(50)&65535)==65535,"missing cadence");
    d=new BandProtocol.Decoder();d.accept(chunks.get(0),0);check(d.accept(chunks.get(chunks.size()-1),10)==null,"missing fragments rejected");
    d=new BandProtocol.Decoder();d.accept(chunks.get(0),0);check(d.accept(chunks.get(1),5000)==null,"expired assembly rejected");
    byte[] encrypted=chunks.get(0).clone();encrypted[1]|=8;check(new BandProtocol.Decoder().accept(encrypted,0)==null,"no encrypted bypass");
    d=new BandProtocol.Decoder();byte[] huge=chunks.get(0).clone();ByteBuffer.wrap(huge).order(ByteOrder.LITTLE_ENDIAN).putInt(5,1000000000);check(d.accept(huge,0)==null,"bounded allocation");
    check(Arrays.equals(BandProtocol.unhex(BandProtocol.hex(app)),app),"hex roundtrip");
    if(args.length>0)Files.write(Paths.get(args[0]),app);
    System.out.println("BandProtocol: Java wire fixture, fragmentation, ordering, expiry, encryption rejection and bounds passed");
  }
}
