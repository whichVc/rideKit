(() => {
  var app=__$$hmAppManager$$__.currentApp,r=app.ridekit;
  var widgets={},tick=null,vibrate=null,buzz=null,lastAlert=0,lastHello=0,brightUntil=0;
  function text(id,x,y,w,h,size,value,color){widgets[id]=hmUI.createWidget(hmUI.widget.TEXT,{x:x,y:y,w:w,h:h,text_size:size,text:value,color:color||0xf3f7fa,align_h:hmUI.align.CENTER_H,align_v:hmUI.align.CENTER_V});}
  function set(id,value,color){var p={text:value};if(color)p.color=color;widgets[id].setProperty(hmUI.prop.MORE,p);}
  function clock(t){var h=Math.floor(t/3600),m=Math.floor(t/60)%60,s=Math.floor(t)%60;return (h<10?'0':'')+h+':'+(m<10?'0':'')+m+':'+(s<10?'0':'')+s;}
  function render(){
    var s=r.snapshot,now=Date.now(),age=r.received?now-r.received:Infinity,fresh=age<=8000;
    if(s&&s.state===1&&fresh){if(now>brightUntil){try{hmSetting.setBrightScreen(60);brightUntil=now+30000;}catch(e){}}}else if(brightUntil){try{hmSetting.setBrightScreenCancel();}catch(e){}brightUntil=0;}
    set('state',!s?'等待手机':s.state===3?'骑行结束':!fresh?'连接中断':s.state===1?'骑行中':s.state===2?'已暂停':'未开始',!fresh||s&&s.state===2?0xffcc80:0xb9f568);
    set('speed',s&&s.state===3?'0.0':!s||!fresh||s.state===1&&(!s.gps||s.age+age/1000>6)?'--':(s.state===1?s.speed:0).toFixed(1));
    set('distance',s?(s.distance/1000).toFixed(2):'0.00');set('average',s?s.average.toFixed(1):'0.0');
    widgets.distance.setProperty(hmUI.prop.MORE,{text_size:s&&s.distance>=1000000?20:26});widgets.time.setProperty(hmUI.prop.MORE,{text_size:s&&s.elapsed>=360000?20:23});
    set('time',clock(s?s.elapsed+(fresh&&s.state===1?Math.floor(age/1000):0):0));
    set('heart',r.heart>0&&now-r.heartAt<15000?String(r.heart):'--');set('cadence',s&&fresh&&s.cadence!==65535?String(s.cadence):'--');
    var foot=!s?'请在手机开始骑行':s.state===3?'最近记录 · 已停止定位':!fresh?'数据已过期，等待同步':s.state===2?'已暂停，手机控制':!s.gps||s.age+age/1000>6?'GPS 失联，速度无效':'已同步 · GPS ±'+s.accuracy+'米';
    if(r.linkError)foot=r.linkError;if(r.storageError)foot='快照保存失败';
    set('foot',foot,!fresh?0xffcc80:0x98a9b7);
    var alert=fresh&&s&&s.text&&s.kind>0&&s.expiry>s.unix+age/1000;
    set('alert',alert?s.text.substring(0,24):'',0xb9f568);
    if(alert&&s.alertId!==lastAlert){lastAlert=s.alertId;if(vibrate){vibrate.stop();vibrate.scene=25;vibrate.start();if(buzz!==null)timer.stopTimer(buzz);buzz=timer.createTimer(700,0,function(){vibrate.stop();buzz=null;});}}
    if(!fresh&&(!s||s.state!==3)&&now-lastHello>10000){lastHello=now;r.hello();}
  }
  app.current.module=DeviceRuntimeCore.Page({onInit:function(){
    text('state',20,28,152,24,15,'等待手机',0xb9f568);
    text('speedLabel',12,64,168,22,14,'实时速度 · km/h',0x98a9b7);text('speed',8,85,176,68,58,'--',0xb9f568);
    text('heartLabel',12,166,168,22,14,'心率 · bpm',0x98a9b7);text('heart',12,187,168,55,44,'--',0xff9a8b);
    text('distanceLabel',8,261,86,20,12,'里程 · km',0x98a9b7);text('avgLabel',98,261,86,20,12,'均速 · km/h',0x98a9b7);
    text('distance',8,286,86,36,26,'0.00');text('average',98,286,86,36,26,'0.0');
    text('timeLabel',9,338,108,20,12,'骑行时长',0x98a9b7);text('cadLabel',121,338,64,20,12,'踏频 rpm',0x98a9b7);
    text('time',6,363,116,32,23,'00:00:00');text('cadence',123,363,61,32,25,'--');
    text('foot',12,405,168,25,12,'请在手机开始骑行',0x98a9b7);text('alert',16,431,160,40,14,'',0xb9f568);
    try{vibrate=hmSensor.createSensor(hmSensor.id.VIBRATE);}catch(e){}
    r.start();r.onChange=render;render();tick=timer.createTimer(1000,1000,render);
  },onDestroy:function(){r.stop();if(tick!==null)timer.stopTimer(tick);if(buzz!==null)timer.stopTimer(buzz);if(vibrate)vibrate.stop();try{hmSetting.setBrightScreenCancel();}catch(e){}tick=null;buzz=null;}});
})();
