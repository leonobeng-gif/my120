package com.my120.nativeapp;

import android.app.*;
import android.content.*;
import android.media.*;
import android.os.*;
import java.util.LinkedHashSet;

public class ReminderAlarmService extends Service {
 static final String START="my120.alarm.START", STOP="my120.alarm.STOP", LATER="my120.alarm.LATER", CHANNEL="my120_audible_alarm_v1";
 static final int ID=9102;
 final Handler handler=new Handler(Looper.getMainLooper());
 final LinkedHashSet<String> keys=new LinkedHashSet<>();
 MediaPlayer player; Vibrator vibrator; boolean foreground=false;
 final Runnable timeout=()->finishAlarm(false);
 @Override public IBinder onBind(Intent i){return null;}
 static void channel(Context c){
  NotificationChannel ch=new NotificationChannel(CHANNEL,"My120 audible alarms",NotificationManager.IMPORTANCE_HIGH);
  ch.setDescription("Alarm controls; sound plays through the alarm audio stream.");
  ch.setSound(null,null);ch.enableVibration(false);ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
  c.getSystemService(NotificationManager.class).createNotificationChannel(ch);
 }
 PendingIntent action(String a,int code){return PendingIntent.getService(this,code,new Intent(this,ReminderAlarmService.class).setAction(a),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);}
 Notification notice(){
  Intent i=new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP).putExtra("reminderTab","Routine");
  PendingIntent open=PendingIntent.getActivity(this,9103,i,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
  return new Notification.Builder(this,CHANNEL).setSmallIcon(R.drawable.ic_reminder).setContentTitle("My120 Hub · Alarm").setContentText(keys.contains("test")&&keys.size()==1?"Test alarm · Dismiss or snooze":"Scheduled reminder · Dismiss or snooze").setCategory(Notification.CATEGORY_ALARM).setVisibility(Notification.VISIBILITY_PUBLIC).setOngoing(true).setOnlyAlertOnce(true).setContentIntent(open).addAction(new Notification.Action.Builder(null,"Dismiss",action(STOP,9104)).build()).addAction(new Notification.Action.Builder(null,"Snooze "+ReminderReceiver.snoozeMinutes(this)+"m",action(LATER,9105)).build()).build();
 }
 @Override public int onStartCommand(Intent intent,int flags,int id){
  if(intent==null){stopSelf();return START_NOT_STICKY;}
  String action=intent.getAction();
  if(STOP.equals(action)||LATER.equals(action)){finishAlarm(LATER.equals(action));return START_NOT_STICKY;}
  if(!START.equals(action)){stopSelf();return START_NOT_STICKY;}
  String key=intent.getStringExtra("key");if(key==null){stopSelf();return START_NOT_STICKY;}keys.add(key);
  channel(this);
  try{startForeground(ID,notice());foreground=true;}catch(RuntimeException e){ReminderReceiver.notifyRoutine(this,key);finishAlarm(false);return START_NOT_STICKY;}
  if(player==null){
   try{
    android.net.Uri tone=RingtoneManager.getActualDefaultRingtoneUri(this,RingtoneManager.TYPE_ALARM);
    if(tone==null)tone=RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
    player=new MediaPlayer();player.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());player.setDataSource(this,tone);player.setLooping(true);
    player.setOnPreparedListener(p->{if(player==p)try{p.start();}catch(RuntimeException ignored){}});
    player.setOnErrorListener((p,w,x)->{if(player==p){try{p.release();}catch(Exception ignored){}player=null;}return true;});
    player.prepareAsync();
   }catch(Exception e){if(player!=null){try{player.release();}catch(Exception ignored){}player=null;}}
   if(ReminderReceiver.vibration(this)){try{vibrator=(Vibrator)getSystemService(VIBRATOR_SERVICE);if(vibrator!=null&&vibrator.hasVibrator())vibrator.vibrate(VibrationEffect.createWaveform(new long[]{0,500,1000},0),new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build());}catch(Exception ignored){}}
  }
  handler.removeCallbacks(timeout);handler.postDelayed(timeout,60000L);return START_NOT_STICKY;
 }
 void silence(){handler.removeCallbacks(timeout);if(player!=null){try{player.release();}catch(Exception ignored){}player=null;}if(vibrator!=null){vibrator.cancel();vibrator=null;}}
 void finishAlarm(boolean snooze){silence();if(snooze)for(String key:keys)ReminderReceiver.snooze(this,key);keys.clear();if(foreground){stopForeground(STOP_FOREGROUND_REMOVE);foreground=false;}stopSelf();}
 @Override public void onDestroy(){silence();super.onDestroy();}
}
