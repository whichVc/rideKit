package cn.william.ridekit;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;

public class MainActivity extends Activity {
    final Handler handler=new Handler(Looper.getMainLooper());
    static final int BG=0xff0b1014, CARD=0xff151e25, INK=0xfff3f7fa, MUTED=0xff98a9b7, GREEN=0xffb9f568;
    TextView speed, distance, duration, average, status, state, drinkValue, bandStatus, alertBanner;
    Button start,pause,stop;
    LinearLayout root,home,settings;
    boolean settingsOpen;
    int pad;
    int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    @Override public void onCreate(Bundle b) {
        super.onCreate(b);getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
        getWindow().getDecorView().setSystemUiVisibility(0);
        pad=dp(20);
        root=column();root.setBackgroundColor(BG);root.setPadding(pad,pad,pad,pad);setContentView(root);
        root.setOnApplyWindowInsetsListener((v,insets)->{ android.graphics.Insets sys=insets.getInsets(WindowInsets.Type.systemBars());v.setPadding(pad,pad+sys.top,pad,pad+sys.bottom);return insets; });
        home=column();settings=column();root.addView(home,new LinearLayout.LayoutParams(-1,-1));root.addView(settings,new LinearLayout.LayoutParams(-1,-1));
        LinearLayout heading=row();home.addView(heading);
        TextView brand=label("RideKit",26,INK);brand.setTypeface(null,1);heading.addView(brand,new LinearLayout.LayoutParams(0,-2,1));
        heading.addView(action("设置",()->showSettings(true),CARD,INK));
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);home.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout body=column();body.setGravity(Gravity.CENTER_VERTICAL);scroll.addView(body);
        state=label("准备出发",14,GREEN);state.setGravity(Gravity.CENTER);body.addView(state);
        TextView caption=label("实时速度",14,MUTED);caption.setGravity(Gravity.CENTER);body.addView(caption);
        speed=label("0.0",96,INK);speed.setTypeface(android.graphics.Typeface.create("sans-serif-condensed",1));speed.setGravity(Gravity.CENTER);speed.setIncludeFontPadding(false);speed.setAutoSizeTextTypeUniformWithConfiguration(40,96,1,android.util.TypedValue.COMPLEX_UNIT_SP);body.addView(speed,new LinearLayout.LayoutParams(-1,dp(126)));
        TextView unit=label("km/h",18,GREEN);unit.setGravity(Gravity.CENTER);body.addView(unit);
        LinearLayout metrics=row();metrics.setPadding(dp(6),dp(20),dp(6),dp(20));metrics.setBackground(shape(CARD));LinearLayout.LayoutParams mp=new LinearLayout.LayoutParams(-1,-2);mp.topMargin=dp(30);body.addView(metrics,mp);
        distance=metric(metrics,"里程","0.00","km");average=metric(metrics,"均速","0.0","km/h");duration=metric(metrics,"时长","00:00:00","时:分:秒");
        status=label("尚未开始 · 到室外获取 GPS",13,MUTED);status.setGravity(Gravity.CENTER);status.setPadding(0,dp(22),0,dp(20));body.addView(status);
        alertBanner=label("",14,GREEN);alertBanner.setGravity(Gravity.CENTER);body.addView(alertBanner);
        LinearLayout controls=row();controls.setPadding(0,dp(12),0,0);home.addView(controls);
        start=action("开始",()->begin(),GREEN,BG);pause=action("暂停",()->command("pause"),CARD,INK);stop=action("结束",()->new AlertDialog.Builder(this).setTitle("结束骑行？").setMessage("保存本次骑行记录并停止定位。").setPositiveButton("结束并保存",(d,w)->command("stop")).setNegativeButton("继续骑行",null).show(),0xff322026,0xffffb2b8);
        for(Button button:new Button[]{start,pause,stop}){LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(0,dp(58),1);bp.setMargins(dp(3),0,dp(3),0);controls.addView(button,bp);}
        buildSettings();showSettings(b!=null&&b.getBoolean("settings"));update();
    }
    LinearLayout column(){LinearLayout v=new LinearLayout(this);v.setOrientation(1);return v;}
    LinearLayout row(){LinearLayout v=new LinearLayout(this);v.setGravity(Gravity.CENTER_VERTICAL);return v;}
    android.graphics.drawable.GradientDrawable shape(int color){android.graphics.drawable.GradientDrawable d=new android.graphics.drawable.GradientDrawable();d.setColor(color);d.setCornerRadius(dp(18));return d;}
    TextView label(String s,int size,int color){TextView v=new TextView(this);v.setText(s);v.setTextSize(size);v.setTextColor(color);v.setPadding(0,dp(5),0,dp(5));return v;}
    Button action(String s,Runnable run,int color,int ink){Button b=new Button(this);b.setText(s);b.setTextSize(15);b.setAllCaps(false);b.setTextColor(ink);b.setBackground(shape(color));b.setMinHeight(dp(48));b.setOnClickListener(v->run.run());return b;}
    TextView metric(LinearLayout parent,String title,String value,String unit){LinearLayout c=column();c.setGravity(Gravity.CENTER);parent.addView(c,new LinearLayout.LayoutParams(0,-2,1));c.addView(label(title,12,MUTED));TextView v=label(value,22,INK);v.setGravity(Gravity.CENTER);v.setTypeface(android.graphics.Typeface.MONOSPACE,1);v.setSingleLine(true);v.setAutoSizeTextTypeUniformWithConfiguration(12,22,1,android.util.TypedValue.COMPLEX_UNIT_SP);c.addView(v,new LinearLayout.LayoutParams(-1,dp(38)));c.addView(label(unit,11,MUTED));return v;}
    void setting(LinearLayout parent,String title,String detail,Runnable run){LinearLayout box=column();box.setPadding(dp(16),dp(12),dp(16),dp(12));box.setBackground(shape(CARD));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(8);parent.addView(box,lp);box.addView(label(title+"  ›",16,INK));box.addView(label(detail,12,MUTED));box.setFocusable(true);box.setClickable(true);box.setContentDescription(title+"，"+detail);box.setOnClickListener(v->run.run());}
    void buildSettings(){
        LinearLayout header=row();settings.addView(header);header.addView(action("‹ 返回",()->showSettings(false),CARD,INK));TextView title=label("  设置",24,INK);header.addView(title);
        ScrollView scroll=new ScrollView(this);settings.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));LinearLayout content=column();content.setPadding(0,dp(22),0,0);scroll.addView(content);
        content.addView(label("提醒与手环",13,GREEN));
        bandStatus=label("",13,MUTED);content.addView(bandStatus);
        setting(content,"Gadgetbridge 数据连接","配置手环地址与 BLE Intent 回传",()->bandConnection());
        drinkValue=label("",13,MUTED);content.addView(drinkValue);
        setting(content,"补水间隔","15 / 20 / 30 分钟 · 下次开始生效",()->new AlertDialog.Builder(this).setTitle("补水提醒间隔（下次开始生效）").setSingleChoiceItems(new String[]{"15 分钟","20 分钟","30 分钟"},Arrays.asList(15,20,30).indexOf(RideService.prefs(this).getInt("drink",20)),(d,w)->{RideService.prefs(this).edit().putInt("drink",new int[]{15,20,30}[w]).apply();refreshSettings();d.dismiss();}).setNegativeButton("取消",null).show());
        setting(content,"发送手环测试通知","通知转发 + 骑行期间的手环提醒条",()->{
            if(!notificationsAllowed()){requestNotifications();return;}
            RideService.message(this,30,RideService.ALERT,"骑行助手连接测试","看到这条消息说明通知转发成功。补水提醒也会通过通知发送。");
            if(RideService.current!=null)RideService.current.alert(3,"RideKit 通道测试");
            new AlertDialog.Builder(this).setMessage("在 Gadgetbridge 中允许“骑行助手”通知。骑行期间同时发送手环提醒条；收到通知不等于数据通道已连接，请查看同步回执状态。").setPositiveButton("知道了",null).show();
        });
        Switch brief=new Switch(this);brief.setText("每分钟骑行简报");brief.setTextColor(INK);brief.setMinHeight(dp(56));brief.setChecked(RideService.prefs(this).getBoolean("brief",false));brief.setOnCheckedChangeListener((v,c)->RideService.prefs(this).edit().putBoolean("brief",c).apply());content.addView(brief);content.addView(label("可能触发手环震动",12,MUTED));
        setting(content,"导航通知转发","高德 / 百度 / 腾讯地图 · 仅骑行期间",()->navigation());
        content.addView(label("骑行记录",13,GREEN));
        setting(content,"骑行历史","查看本地最近 50 次骑行",()->history());
        setting(content,"导出 GPX","导出本次 / 最近一次轨迹",()->export());
        content.addView(label("轨迹仅保存在手机本地。均速包含骑行中的停车时间，排除手动暂停。GPS 失联时速度归零，里程可能少计。",13,MUTED));
        content.addView(label("手环只展示数据，操作在手机完成。数据通道使用 Gadgetbridge BLE Intent；只有收到回执才显示已同步。熄屏后手机继续记录，手环唤醒恢复快照再同步。踏频保留扩展位，未接入时显示 --。",13,MUTED));
    }
    void refreshSettings(){drinkValue.setText("当前补水间隔："+RideService.prefs(this).getInt("drink",20)+" 分钟");}
    void bandConnection(){
        LinearLayout box=column();box.setPadding(pad,pad,pad,pad);
        box.addView(label("从 Gadgetbridge 设备信息复制蓝牙地址",14,MUTED));
        EditText address=new EditText(this);address.setSingleLine(true);address.setHint("AA:BB:CC:DD:EE:FF");address.setText(RideService.prefs(this).getString("band_address",""));box.addView(address);
        Spinner version=new Spinner(this);String[] packages={"nodomain.freeyourgadget.gadgetbridge","nodomain.freeyourgadget.gadgetbridge.nightly","nodomain.freeyourgadget.gadgetbridge.nightly_nopebble"};
        version.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"Gadgetbridge 正式版","Gadgetbridge Nightly","Nightly No Pebble"}));
        int selected=Arrays.asList(packages).indexOf(RideService.prefs(this).getString("band_package",packages[0]));version.setSelection(Math.max(0,selected));box.addView(version);
        box.addView(label("在 Gadgetbridge 的设备设置 → 开发者设置 → BLE Intent API 中启用读写和通知回传，目标包名设为 cn.william.ridekit，然后重新连接手环。此接口允许本机 App 访问设备，使用后可关闭。无需解绑或提供认证密钥。",13,MUTED));
        box.addView(label("本版为通道验证版：需要固件提供未加密的应用端点，实际兼容性以手环回执为准。",13,MUTED));
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("手环数据连接").setView(box).setPositiveButton("保存",null).setNegativeButton("取消",null).create();dialog.setOnShowListener(x->dialog.getButton(-1).setOnClickListener(v->{String mac=address.getText().toString().trim().toUpperCase(Locale.ROOT);if(!mac.isEmpty()&&!mac.matches("([0-9A-F]{2}:){5}[0-9A-F]{2}")){address.setError("请输入完整蓝牙地址");return;}RideService.prefs(this).edit().putString("band_address",mac).putString("band_package",packages[version.getSelectedItemPosition()]).apply();RideService s=RideService.current;if(s!=null){if(s.bridge!=null)s.bridge.close();s.bridge=new BandBridge(s);}dialog.dismiss();update();}));dialog.show();
    }
    void showSettings(boolean show){settingsOpen=show;home.setVisibility(show?View.GONE:View.VISIBLE);settings.setVisibility(show?View.VISIBLE:View.GONE);if(show)refreshSettings();}
    @Override public void onBackPressed(){if(settingsOpen)showSettings(false);else super.onBackPressed();}
    @Override public void onSaveInstanceState(Bundle out){out.putBoolean("settings",settingsOpen);super.onSaveInstanceState(out);}
    boolean fine() {return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED;}
    boolean notificationsAllowed() {return Build.VERSION.SDK_INT<33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED;}
    void requestNotifications() {if(Build.VERSION.SDK_INT>=33)requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},11);}
    void begin() {
        if(!fine()) {requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION},10);return;}
        if(!notificationsAllowed()) {requestNotifications();return;}
        android.location.LocationManager lm=(android.location.LocationManager)getSystemService(LOCATION_SERVICE);
        if(!lm.isProviderEnabled(android.location.LocationManager.GPS_PROVIDER)) {startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS));return;}
        startForegroundService(new Intent(this,RideService.class).setAction("start"));
    }
    void command(String a) {if(RideService.current!=null)startService(new Intent(this,RideService.class).setAction(a));}
    void navigation() {
        boolean enabled=RideService.prefs(this).getBoolean("navigation",false);
        new AlertDialog.Builder(this).setTitle("导航转发" ).setMessage("可选功能：仅在骑行期间转发高德、百度、腾讯地图通知。开启后需手动允许通知访问权限；Android 会授予读取通知的权限。本程序只处理上述地图应用，不保存通知内容。转发可能有延迟，需真机验证。")
          .setPositiveButton(enabled?"关闭转发":"开启并设置权限",(d,w)->{
              RideService.prefs(this).edit().putBoolean("navigation",!enabled).apply();
              if(!enabled)startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
          }).setNegativeButton("取消",null).show();
    }
    final Runnable updater=new Runnable(){public void run(){update();handler.postDelayed(this,1000);}};
    void update() {
        RideService s=RideService.current;boolean active=s!=null && !s.session.isEmpty() && !s.finished;
        double metres=active?s.math.distance:RideService.prefs(this).getFloat("distance",0);
        long ms=active?s.elapsed():RideService.prefs(this).getLong("elapsed",0);
        speed.setText(String.format(Locale.CHINA,"%.1f",active?s.speed():0));distance.setText(String.format(Locale.CHINA,"%.2f",metres/1000));duration.setText(RideService.clock(ms));average.setText(String.format(Locale.CHINA,"%.1f",ms>0?metres*3600/ms:0));
        if(active) status.setText(s.paused?"已暂停":SystemClock.elapsedRealtime()-s.lastFix>6000?"等待 GPS／信号中断，速度已归零":s.status);
        else status.setText(ms>0?"最近一次记录 · 定位已停止":"尚未开始 · 到室外获取 GPS");
        state.setText(active?(s.paused?"已暂停":"骑行中"):s!=null&&s.finished?"已结束 · 同步中":"准备出发");state.setTextColor(active&&s.paused?0xffffcc80:GREEN);
        if(active&&!s.paused&&(s.lastFix==0||SystemClock.elapsedRealtime()-s.lastFix>6000))speed.setText("--");
        start.setEnabled(s==null);start.setText(s==null&&RideService.prefs(this).getBoolean("active",false)?"恢复记录":"开始");pause.setEnabled(active);stop.setEnabled(active);pause.setText(active&&s.paused?"继续":"暂停");
        start.setAlpha(start.isEnabled()?1f:0.35f);pause.setAlpha(active?1f:0.35f);stop.setAlpha(active?1f:0.35f);
        bandStatus.setText(s!=null&&s.bridge!=null?s.bridge.status():RideService.prefs(this).getString("band_address","").isEmpty()?"尚未配置手环":"骑行开始后检测通道");
        alertBanner.setText(s!=null&&s.alertUntil>System.currentTimeMillis()?s.alertText:"");
    }
    @Override public void onResume(){super.onResume();handler.post(updater);}
    @Override public void onPause(){handler.removeCallbacks(updater);super.onPause();}
    @Override public void onRequestPermissionsResult(int request,String[] names,int[] grants){super.onRequestPermissionsResult(request,names,grants);Toast.makeText(this,"权限已更新，请点击开始／测试按钮继续",Toast.LENGTH_LONG).show();}
    void history() {
        StringBuilder out=new StringBuilder();
        try {
            JSONArray a=new JSONArray(RideService.prefs(this).getString("history","[]"));
            SimpleDateFormat f=new SimpleDateFormat("MM-dd HH:mm",Locale.CHINA);
            for(int i=a.length()-1;i>=0;i--){JSONObject r=a.getJSONObject(i);out.append(f.format(new Date(r.getLong("date")))).append(String.format(Locale.CHINA,"  %.2f km  %s\n",r.getDouble("distance")/1000,RideService.clock(r.getLong("elapsed"))));}
        }catch(JSONException ignored){}
        new AlertDialog.Builder(this).setTitle("最近 50 次骑行").setMessage(out.length()>0?out.toString():"暂无已结束的骑行").setPositiveButton("关闭",null).show();
    }
    void export() {
        RideService s=RideService.current;if(s!=null)s.snapshot();
        if(RideService.prefs(this).getString("session","").isEmpty()){Toast.makeText(this,"请先记录一次骑行",Toast.LENGTH_SHORT).show();return;}
        startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/gpx+xml").putExtra(Intent.EXTRA_TITLE,"ridekit-"+new SimpleDateFormat("yyyyMMdd-HHmm",Locale.ROOT).format(new Date())+".gpx"),100);
    }
    @Override public void onActivityResult(int code,int result,Intent data) {
        super.onActivityResult(code,result,data);if(code!=100 || result!=RESULT_OK || data==null || data.getData()==null)return;
        Uri destination=data.getData();
        String session=RideService.prefs(this).getString("session","");
        new Thread(()->{
            try(BufferedReader r=new BufferedReader(new FileReader(new File(getFilesDir(),session+".jsonl")));OutputStream os=getContentResolver().openOutputStream(destination);Writer w=new OutputStreamWriter(os,java.nio.charset.StandardCharsets.UTF_8)) {
                w.write("<?xml version=\"1.0\" encoding=\"UTF-8\"?><gpx version=\"1.1\" creator=\"RideKit\" xmlns=\"http://www.topografix.com/GPX/1/1\"><trk><name>RideKit</name><trkseg>");
                SimpleDateFormat fmt=new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",Locale.ROOT);fmt.setTimeZone(TimeZone.getTimeZone("UTC"));
                String line;long previous=0;
                while((line=r.readLine())!=null){JSONObject p=new JSONObject(line);if(p.optBoolean("break",false)){w.write("</trkseg><trkseg>");previous=0;continue;}long time=p.getLong("time");if(previous>0 && time-previous>20000)w.write("</trkseg><trkseg>");previous=time;w.write("<trkpt lat=\""+p.getDouble("lat")+"\" lon=\""+p.getDouble("lon")+"\"><time>"+fmt.format(new Date(time))+"</time></trkpt>");}
                w.write("</trkseg></trk></gpx>");
                runOnUiThread(()->Toast.makeText(this,"GPX 已导出",Toast.LENGTH_LONG).show());
            }catch(Exception e){runOnUiThread(()->Toast.makeText(this,"导出失败，请检查目标位置是否可写",Toast.LENGTH_LONG).show());}
        }).start();
    }
}
