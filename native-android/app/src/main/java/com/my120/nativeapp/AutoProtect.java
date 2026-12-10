package com.my120.nativeapp;
import android.app.job.*;
import android.content.*;
import android.database.sqlite.SQLiteDatabase;
import org.json.JSONObject;
import java.util.Arrays;

public final class AutoProtect extends JobService {
 static final int JOB=12083, TEST_JOB=12084;
 static final Object LOCK=new Object();
 static android.content.SharedPreferences prefs(Context c){return c.getSharedPreferences("my120_auto",MODE_PRIVATE);}
 static boolean enabled(Context c){return prefs(c).getBoolean("enabled",false);}
 static boolean schedule(Context c){
  JobScheduler js=c.getSystemService(JobScheduler.class);
  if(!enabled(c)){js.cancel(JOB);return true;}
  long period=prefs(c).getBoolean("weekly",false)?604800000L:86400000L;
  JobInfo info=new JobInfo.Builder(JOB,new ComponentName(c,AutoProtect.class)).setPeriodic(period).setPersisted(true).setRequiredNetworkType(prefs(c).getBoolean("wifi",true)?JobInfo.NETWORK_TYPE_UNMETERED:JobInfo.NETWORK_TYPE_ANY).setRequiresCharging(prefs(c).getBoolean("charging",false)).setBackoffCriteria(30000,JobInfo.BACKOFF_POLICY_EXPONENTIAL).build();
  try{return js.schedule(info)==JobScheduler.RESULT_SUCCESS;}catch(RuntimeException ex){prefs(c).edit().putString("status","Unable to schedule automatic backup").apply();return false;}
 }
 static boolean scheduleTest(Context c){
  if(!enabled(c))return false;
  try{JobInfo info=new JobInfo.Builder(TEST_JOB,new ComponentName(c,AutoProtect.class)).setRequiredNetworkType(prefs(c).getBoolean("wifi",true)?JobInfo.NETWORK_TYPE_UNMETERED:JobInfo.NETWORK_TYPE_ANY).setRequiresCharging(prefs(c).getBoolean("charging",false)).setMinimumLatency(1000).build();
  boolean ok=c.getSystemService(JobScheduler.class).schedule(info)==JobScheduler.RESULT_SUCCESS; prefs(c).edit().putString("status",ok?"Test backup requested · waiting for Android":"Test backup could not be scheduled").apply();return ok;}catch(RuntimeException ex){prefs(c).edit().putString("status","Test scheduling failed · "+ex.getClass().getSimpleName()).apply();return false;}
 }
 static void disable(Context c)throws Exception{
  prefs(c).edit().putBoolean("enabled",false).putString("status","Disabled").commit();
  c.getSystemService(JobScheduler.class).cancel(JOB);c.getSystemService(JobScheduler.class).cancel(TEST_JOB);
  synchronized(LOCK){CloudVault.clear(c);}
 }
 static JSONObject snapshot(Context c)throws Exception{
  SQLiteDatabase db=SQLiteDatabase.openDatabase(c.getDatabasePath("my120-local.db").getPath(),null,SQLiteDatabase.OPEN_READWRITE);
  try{return CloudBackup.snapshot(db).put("preferences",preferences(c));}finally{db.close();}
 }
 static JSONObject preferences(Context c)throws Exception{
  JSONObject p=new JSONObject(),sound=new JSONObject();
  java.util.Map<String,?> all=c.getSharedPreferences("MainActivity",MODE_PRIVATE).getAll();
  for(String k:MainActivity.CLOUD_PREFS){Object v=all.get(k);if(v instanceof String||v instanceof Integer||v instanceof Boolean)p.put(k,v);}
  for(String k:new String[]{"audible","vibration","snooze"}){Object v=ReminderReceiver.soundPrefs(c).getAll().get(k);if(v instanceof Boolean||v instanceof Integer)sound.put(k,v);}
  return new JSONObject().put("app",p).put("sound",sound);
 }
 static void enable(Context c,JSONObject session,char[] pass,boolean weekly,boolean wifi,boolean charging)throws Exception{
  synchronized(LOCK){
   if(enabled(c))throw new java.io.IOException("Disable existing AutoProtect first");
   String owner=CloudBackup.owner(session);JSONObject row=CloudBackup.download(session);
   JSONObject remote=CloudBackup.decrypt(row.getString("envelope"),pass,owner);
   if(!CloudBackup.same(remote,snapshot(c)))throw new java.io.IOException("Create and verify a matching manual backup before enabling AutoProtect.");
   CloudVault.save(c,owner,new JSONObject().put("refresh",session.getString("refresh_token")).put("pass",new String(pass)).put("revision",row.getString("updated_at")));
   if(!prefs(c).edit().putString("owner",owner).putBoolean("weekly",weekly).putBoolean("wifi",wifi).putBoolean("charging",charging).putBoolean("enabled",true).putString("status","Enabled · waiting for scheduled backup").commit()||!schedule(c)){disable(c);throw new java.io.IOException("Could not schedule backup");}
  }
 }
 static void runBackup(Context c)throws Exception{
  synchronized(LOCK){
   if(!enabled(c))return;
   String owner=prefs(c).getString("owner","");JSONObject vault=CloudVault.load(c,owner);
   JSONObject session=CloudBackup.refresh(vault.getString("refresh"));
   if(!owner.equals(CloudBackup.owner(session)))throw new java.io.IOException("Account mismatch");
   vault.put("refresh",session.getString("refresh_token"));CloudVault.save(c,owner,vault);
   JSONObject row=CloudBackup.download(session);
   if(!vault.getString("revision").equals(row.getString("updated_at"))){prefs(c).edit().putBoolean("enabled",false).putString("status","Paused · cloud changed. Disable and re-enable after verification.").commit();CloudVault.clear(c);c.getSystemService(JobScheduler.class).cancel(JOB);c.getSystemService(JobScheduler.class).cancel(TEST_JOB);return;}
   char[] pass=vault.getString("pass").toCharArray();
   try{
    JSONObject local=snapshot(c),remote=CloudBackup.decrypt(row.getString("envelope"),pass,owner);
    if(CloudBackup.same(local,remote)){prefs(c).edit().putString("status","Up to date · no changes").apply();return;}
    if(local.getJSONArray("bp").length()+local.getJSONArray("med").length()+local.getJSONArray("intake").length()==0)throw new java.io.IOException("Empty local database");
    if(!enabled(c))return;
    String revision=CloudBackup.conditionalUpload(session,row.getString("updated_at"),CloudBackup.encrypt(local,pass,owner));
    vault.put("revision",revision);CloudVault.save(c,owner,vault);
    prefs(c).edit().putString("status","Backup successful").putLong("last",System.currentTimeMillis()).apply();
   }finally{Arrays.fill(pass,'\0');}
  }
 }
 @Override public boolean onStartJob(JobParameters p){
  new Thread(()->{boolean retry=false;try{runBackup(this);}catch(Exception e){retry=enabled(this);prefs(this).edit().putString("status","Backup not completed · retry scheduled if enabled").apply();}jobFinished(p,retry);},"My120-auto").start();return true;
 }
 @Override public boolean onStopJob(JobParameters p){return enabled(this);}
}
