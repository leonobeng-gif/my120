package com.my120.nativeapp;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.Build;
import java.time.*;
import java.util.*;

public class ReminderReceiver extends BroadcastReceiver {
 static final String CHANNEL="my120_routine_v1", ACTION="com.my120.nativeapp.REMINDER", SNOOZE="com.my120.nativeapp.SNOOZE";
 static android.content.SharedPreferences soundPrefs(Context c){return c.getSharedPreferences("reminder_sound",Context.MODE_PRIVATE);}
 static boolean audible(Context c){return soundPrefs(c).getBoolean("audible",false);}
 static boolean vibration(Context c){return soundPrefs(c).getBoolean("vibration",true);}
 static int snoozeMinutes(Context c){int m=soundPrefs(c).getInt("snooze",5);return m==10||m==15?m:5;}
 static PendingIntent snoozeIntent(Context c,String key){Intent i=new Intent(c,ReminderReceiver.class).setAction(SNOOZE).setData(android.net.Uri.parse("my120://snooze/"+key)).putExtra("key",key);return PendingIntent.getBroadcast(c,0,i,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);}
 static void snooze(Context c,String key){if(key==null||(!key.equals("test")&&!prefs(c).contains(key)))return;AlarmManager a=c.getSystemService(AlarmManager.class);PendingIntent p=snoozeIntent(c,key);long when=android.os.SystemClock.elapsedRealtime()+snoozeMinutes(c)*60000L;if(exact(c)){try{a.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP,when,p);return;}catch(SecurityException ignored){}}a.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP,when,p);}
 static void ring(Context c,String key){Intent i=new Intent(c,ReminderAlarmService.class).setAction(ReminderAlarmService.START).putExtra("key",key);try{c.startForegroundService(i);}catch(RuntimeException e){notifyRoutine(c,key);}}
 static boolean canNotify(Context c){return (Build.VERSION.SDK_INT<33||c.checkSelfPermission("android.permission.POST_NOTIFICATIONS")==PackageManager.PERMISSION_GRANTED)&&c.getSystemService(NotificationManager.class).areNotificationsEnabled();}
 static android.content.SharedPreferences prefs(Context c){return c.getSharedPreferences("routine_reminders",Context.MODE_PRIVATE);}
 static void channel(Context c){NotificationManager n=c.getSystemService(NotificationManager.class);NotificationChannel ch=new NotificationChannel(CHANNEL,"MyRoutine reminders",NotificationManager.IMPORTANCE_HIGH);ch.setDescription("Blood pressure and medication logging reminders");ch.setLockscreenVisibility(Notification.VISIBILITY_PRIVATE);n.createNotificationChannel(ch);}
 static PendingIntent alarm(Context c,String key){Intent i=new Intent(c,ReminderReceiver.class).setAction(ACTION).setData(android.net.Uri.parse("my120://reminder/"+key)).putExtra("key",key);return PendingIntent.getBroadcast(c,0,i,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);}
 static boolean exact(Context c){return Build.VERSION.SDK_INT<31||c.getSystemService(AlarmManager.class).canScheduleExactAlarms();}
 static void schedule(Context c,String key,String time){AlarmManager a=c.getSystemService(AlarmManager.class);PendingIntent p=alarm(c,key);a.cancel(p);try{LocalTime t=LocalTime.parse(time);ZonedDateTime now=ZonedDateTime.now(),next=now.toLocalDate().atTime(t).atZone(now.getZone());if(!next.isAfter(now))next=now.toLocalDate().plusDays(1).atTime(t).atZone(now.getZone());long when=next.toInstant().toEpochMilli();if(exact(c)){try{a.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,when,p);return;}catch(SecurityException ignored){}}a.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,when,p);}catch(RuntimeException ignored){}}
 static void update(Context c,Map<String,String> schedules){Map<String,?> old=prefs(c).getAll();for(String k:old.keySet())if(!schedules.containsKey(k)){c.getSystemService(AlarmManager.class).cancel(alarm(c,k));c.getSystemService(AlarmManager.class).cancel(snoozeIntent(c,k));}android.content.SharedPreferences.Editor e=prefs(c).edit().clear();for(Map.Entry<String,String> item:schedules.entrySet())e.putString(item.getKey(),item.getValue());e.commit();restore(c);}
 static void restore(Context c){for(Map.Entry<String,?> e:prefs(c).getAll().entrySet())if(e.getValue() instanceof String)schedule(c,e.getKey(),(String)e.getValue());}
 @Override public void onReceive(Context c,Intent i){
  boolean snoozed=SNOOZE.equals(i.getAction());if(!ACTION.equals(i.getAction())&&!snoozed){restore(c);return;}
  String key=i.getStringExtra("key");if(key==null)return;String time=prefs(c).getString(key,null);
  if(time==null&&!(snoozed&&key.equals("test")))return;if(!snoozed)schedule(c,key,time);
  if(!canNotify(c))return;
  if(audible(c)||key.equals("test"))ring(c,key);else notifyRoutine(c,key);
 }
 static void notifyRoutine(Context c,String key){
  channel(c);if(!canNotify(c))return;NotificationManager nm=c.getSystemService(NotificationManager.class);
  Intent launch=new Intent(c,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP).putExtra("reminderTab",key.startsWith("bp")?"BP":"Routine");
  PendingIntent tap=PendingIntent.getActivity(c,key.startsWith("bp")?71:72,launch,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
  Notification n=new Notification.Builder(c,CHANNEL).setSmallIcon(R.drawable.ic_reminder).setContentTitle("My120 Hub • Routine reminder").setContentText("Open My120 Hub to review your scheduled routine.").setContentIntent(tap).setAutoCancel(true).setVisibility(Notification.VISIBILITY_PRIVATE).build();
  nm.notify(key,71,n);
 }
}
