package cn.william.ridekit;

import android.app.Notification;
import android.service.notification.*;
import android.os.*;

/** Optional, local-only forwarding. Reads only notifications from these three map apps. */
public class NavigationListener extends NotificationListenerService {
    private String previous="";
    private long lastSent;
    @Override public void onNotificationPosted(StatusBarNotification sbn) {
        RideService ride=RideService.current;
        if(ride==null || ride.paused || !RideService.prefs(this).getBoolean("navigation",false)) return;
        String pkg=sbn.getPackageName();
        if(!pkg.equals("com.autonavi.minimap") && !pkg.equals("com.baidu.BaiduMap") && !pkg.equals("com.tencent.map")) return;
        Bundle b=sbn.getNotification().extras;
        CharSequence title=b.getCharSequence(Notification.EXTRA_TITLE,""), body=b.getCharSequence(Notification.EXTRA_TEXT,"");
        String text=title+" · "+body;
        long now=SystemClock.elapsedRealtime();
        if(text.equals(previous) || now-lastSent<5000 || text.trim().equals("·")) return;
        previous=text;lastSent=now;
        RideService.message(this,22,RideService.NAV,"导航提示",text);
        ride.alert(2,text);
    }
}
