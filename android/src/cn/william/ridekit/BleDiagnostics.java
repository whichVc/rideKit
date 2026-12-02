package cn.william.ridekit;

/** Local counters only: never treat Android broadcast completion as a band ACK. */
final class BleDiagnostics {
    int probes, broadcasts, targetFrames, messages, malformed, encrypted;
    long firstProbe=-1;
    void probe(long now){if(firstProbe<0)firstProbe=now;probes++;}
    boolean expired(long now){return firstProbe>=0&&now-firstProbe>=30000;}
    String waiting(long now){
        if(!expired(now))return "检测中（最多 30 秒）";
        if(broadcasts==0)return "BLE 未收到回传：检查 Gadgetbridge 包名、回传包名及重连";
        if(targetFrames==0)return "BLE 有回传，但没有 0017 通道数据：检查特征筛选";
        if(messages==0)return "BLE 收到 0017 数据，但未解析出明文消息";
        return "BLE 回传正常，但未收到应用通道清单";
    }
    String counts(){return "探测="+probes+" 广播="+broadcasts+" 0017="+targetFrames+" 消息="+messages+" 格式错误="+malformed+" 加密帧="+encrypted;}
}
