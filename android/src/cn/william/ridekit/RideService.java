package cn.william.ridekit;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.location.*;
import android.os.*;
import org.json.*;
import java.io.*;
import java.util.*;

public class RideService extends Service implements LocationListener {
    static volatile RideService current;
    final RideMath math=new RideMath();
    final Handler handler=new Handler(Looper.getMainLooper());
    LocationManager gps;
    boolean paused;
    long accumulated, resumedAt, lastFix, nextDrink, lastSnapshot, lastBrief;
    String session="", status="等待 GPS，请到室外";
    BufferedWriter track;
    BandBridge bridge;
    boolean finished;
    int accuracy=65535,alertKind,drinkInterval=20;
    long alertId,alertUntil;
    String alertText="";
    long sessionNumber(){try{return Long.parseLong(session.substring(5))&0xffffffffL;}catch(Exception e){return 0;}}
    void alert(int kind,String text){alertKind=kind;alertText=text;alertId=System.currentTimeMillis()&0xffffffffL;alertUntil=System.currentTimeMillis()+12000;if(bridge!=null)bridge.tick(true);}
    static final String RUN="ride", ALERT="reminders", BRIEF="brief", NAV="navigation";
    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("ridekit",MODE_PRIVATE); }
    NotificationManager nm() { return (NotificationManager)getSystemService(NOTIFICATION_SERVICE); }
    @Override public void onCreate() {
        super.onCreate(); current=this;
        channels(this);
        gps=(LocationManager)getSystemService(LOCATION_SERVICE);
    }
    static void channels(Context c) {
        NotificationManager n=(NotificationManager)c.getSystemService(NOTIFICATION_SERVICE);
        n.createNotificationChannel(new NotificationChannel(RUN,"骑行记录（常驻）",NotificationManager.IMPORTANCE_LOW));
        n.createNotificationChannel(new NotificationChannel(ALERT,"补水与测试提醒（转发到手环）",NotificationManager.IMPORTANCE_HIGH));
        n.createNotificationChannel(new NotificationChannel(BRIEF,"骑行简报（转发到手环）",NotificationManager.IMPORTANCE_DEFAULT));
        n.createNotificationChannel(new NotificationChannel(NAV,"导航提示（转发到手环）",NotificationManager.IMPORTANCE_HIGH));
    }
    static Notification.Builder base(Context c,String channel,String title,String body) {
        Intent i=new Intent(c,MainActivity.class);
        return new Notification.Builder(c,channel).setSmallIcon(android.R.drawable.ic_menu_compass)
            .setContentTitle(title).setContentText(body).setStyle(new Notification.BigTextStyle().bigText(body))
            .setContentIntent(PendingIntent.getActivity(c,0,i,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT));
    }
    static void message(Context c,int id,String channel,String title,String body) {
        channels(c);
        ((NotificationManager)c.getSystemService(NOTIFICATION_SERVICE)).notify(id,base(c,channel,title,body).build());
    }
    @Override public int onStartCommand(Intent intent,int flags,int id) {
        if (intent==null && !prefs(this).getBoolean("active",false)) { stopSelf();return START_NOT_STICKY; }
        String action=intent==null?"restore":intent.getAction();
        if(("pause".equals(action)||"stop".equals(action))&&session.isEmpty()&&!prefs(this).getBoolean("active",false)){stopSelf();return START_NOT_STICKY;}
        if ("stop".equals(action)&&!session.isEmpty()) { finishRide();return START_NOT_STICKY; }
        if ("pause".equals(action)&&!session.isEmpty()) { togglePause();return START_STICKY; }
        if (!session.isEmpty()) return START_STICKY;
        boolean restore=prefs(this).getBoolean("active",false);
        session=restore?prefs(this).getString("session",""):"ride_"+System.currentTimeMillis();
        if(!session.matches("ride_[0-9]+")){stopSelf();return START_NOT_STICKY;}
        resumedAt=SystemClock.elapsedRealtime();
        if(restore){math.distance=prefs(this).getFloat("distance",0);accumulated=prefs(this).getLong("elapsed",0);paused=true;status="记录已恢复并暂停，点击继续骑行";}
        drinkInterval=restore?prefs(this).getInt("sessionDrink",20):prefs(this).getInt("drink",20);
        nextDrink=restore?prefs(this).getLong("nextDrink",accumulated+drinkInterval*60000L):drinkInterval*60000L;
        try {
            startForeground(1,notification(),ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION);
            track=new BufferedWriter(new FileWriter(new File(getFilesDir(),session+".jsonl"),true));
            if(restore){track.write("{\"break\":true}");track.newLine();}
            gps.requestLocationUpdates(LocationManager.GPS_PROVIDER,1000,0,this);
            prefs(this).edit().putBoolean("active",true).putInt("sessionDrink",drinkInterval).putString("session",session).putFloat("distance",(float)math.distance).putLong("elapsed",elapsed()).commit();
            bridge=new BandBridge(this);
            handler.post(tick);
            if("stop".equals(action))finishRide();
        } catch (Exception e) {
            status="无法启动定位，请检查定位开关及精确位置权限";
            message(this,2,ALERT,"定位启动失败",status);
            stopSelf();
        }
        return START_STICKY;
    }
    long elapsed() { return accumulated+(paused ? 0 : SystemClock.elapsedRealtime()-resumedAt); }
    double speed() { return paused || SystemClock.elapsedRealtime()-lastFix>6000 ? 0 : math.speed; }
    String brief() { return String.format(Locale.CHINA,"%.1f km/h · %.2f km · %s",speed(),math.distance/1000,clock(elapsed())); }
    static String clock(long ms) { long s=ms/1000; return String.format(Locale.ROOT,"%02d:%02d:%02d",s/3600,s/60%60,s%60); }
    Notification notification() {
        if(finished)return base(this,RUN,"骑行已结束，正在同步",brief()).setOngoing(true).build();
        Intent p=new Intent(this,RideService.class).setAction("pause");
        Intent s=new Intent(this,RideService.class).setAction("stop");
        return base(this,RUN,paused?"骑行已暂停":"骑行记录中",brief()).setOngoing(true)
            .addAction(new Notification.Action.Builder(null,paused?"继续":"暂停",PendingIntent.getService(this,1,p,PendingIntent.FLAG_IMMUTABLE)).build())
            .addAction(new Notification.Action.Builder(null,"结束并保存",PendingIntent.getService(this,2,s,PendingIntent.FLAG_IMMUTABLE)).build()).build();
    }
    final Runnable tick=new Runnable() { public void run() {
        long now=SystemClock.elapsedRealtime();
        if (!finished && !paused && elapsed()>=nextDrink) {
            message(RideService.this,20,ALERT,"该补水了","已骑行 "+clock(elapsed())+"，按需少量补水。");
            alert(1,"该补水了，按需少量补水");
            nextDrink=elapsed()+drinkInterval*60000L;
        }
        if (now-lastSnapshot>=5000) { snapshot();lastSnapshot=now; }
        if (!paused && prefs(RideService.this).getBoolean("brief",false) && now-lastBrief>=60000) {
            message(RideService.this,21,BRIEF,"骑行简报",brief());lastBrief=now;
        }
        nm().notify(1,notification());
        if(bridge!=null)bridge.tick(false);
        handler.postDelayed(this,1000);
    }};
    void snapshot() {
        prefs(this).edit().putFloat("distance",(float)math.distance).putLong("elapsed",elapsed()).putString("session",session).putLong("nextDrink",nextDrink).apply();
        if (track!=null) try { track.flush(); } catch(IOException ignored) { status="轨迹写入失败，请检查存储空间"; }
    }
    void togglePause() {
        if (session.isEmpty()||finished) return;
        if (paused) { resumedAt=SystemClock.elapsedRealtime();paused=false;status="等待新的 GPS 定位"; }
        else {
            accumulated=elapsed();paused=true;status="已暂停，暂停时不累计里程与时间";
            try { if(track!=null){track.write("{\"break\":true}");track.newLine();} } catch(IOException ignored){}
        }
        lastFix=0;math.resetAnchor();snapshot();nm().notify(1,notification());if(bridge!=null)bridge.tick(true);
    }
    void finishRide() {
        if(finished)return;
        if (!session.isEmpty()) {
            if (!paused) accumulated=elapsed(); paused=true;snapshot();
            try {
                JSONArray history=new JSONArray(prefs(this).getString("history","[]"));
                JSONObject row=new JSONObject().put("session",session).put("distance",math.distance).put("elapsed",accumulated).put("date",System.currentTimeMillis());
                history.put(row);
                while(history.length()>50) history.remove(0);
                prefs(this).edit().putString("history",history.toString()).apply();
            } catch(JSONException ignored) {}
        }
        finished=true;prefs(this).edit().putBoolean("active",false).commit();
        if(gps!=null)gps.removeUpdates(this);
        if(bridge!=null)bridge.tick(true);
        handler.postDelayed(()->{stopForeground(STOP_FOREGROUND_REMOVE);stopSelf();},6000);
    }
    @Override public void onLocationChanged(Location l) {
        if (paused||finished) return;
        long now=SystemClock.elapsedRealtime();
        if (!l.hasAccuracy() || !math.accept(l.getLatitude(),l.getLongitude(),l.getAccuracy(),l.getElapsedRealtimeNanos()/1000000,now,l.hasSpeed()?l.getSpeed():-1)) { status="GPS 精度不足／异常定位已过滤";return; }
        lastFix=now;accuracy=Math.round(l.getAccuracy());status="GPS ±"+accuracy+" 米";
        try {
            if(track!=null) {
                JSONObject row=new JSONObject().put("lat",l.getLatitude()).put("lon",l.getLongitude()).put("time",l.getTime());
                track.write(row.toString());track.newLine();
            }
        } catch(Exception e) { status="轨迹写入失败，请检查存储空间"; }
    }
    @Override public void onProviderDisabled(String provider) { status="系统定位已关闭";math.resetAnchor(); }
    @Override public void onProviderEnabled(String provider) { status="等待 GPS"; }
    @Override public void onStatusChanged(String provider,int status,Bundle extras) {}
    @Override public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if(bridge!=null)bridge.close();
        if(gps!=null) gps.removeUpdates(this);
        if(!session.isEmpty()) snapshot();
        try { if(track!=null)track.close(); }catch(IOException ignored){}
        current=null;super.onDestroy();
    }
    @Override public IBinder onBind(Intent i) { return null; }
}
