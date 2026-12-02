package cn.william.ridekit;
public class BleDiagnosticsTest {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args){
        BleDiagnostics d=new BleDiagnostics();check(!d.expired(40000));d.probe(100);
        check(!d.expired(30099));check(d.waiting(30100).contains("未收到回传"));
        d.broadcasts++;check(d.waiting(30100).contains("没有 0017"));
        d.targetFrames++;check(d.waiting(30100).contains("未解析"));
        d.messages++;check(d.waiting(30100).contains("未收到应用通道清单"));
        d.probe(10100);d.probe(20100);check(d.firstProbe==100&&d.probes==3);
        System.out.println("BLE diagnostics: timeout boundaries and receive stages passed");
    }
}
