package com.my120.nativeapp;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.util.Base64;
import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.*;
import javax.crypto.*;
import javax.crypto.spec.*;

final class CloudBackup {
 static final String URL="https://gbajmoxtvrhwlwhbzlty.supabase.co", KEY="sb_publishable_hyy0osr47TrcJiuLt-do6g_9c_I4xc7";
 static final int MAX=2097152, ROUNDS=600000;
 static final String[] TABLES={"bp","med","intake"};
 static final String[][] COLS={{"id","at","sys","dia","pulse","notes"},{"id","name","dose","qty","stock","capacity","time"},{"id","med","name","dose","qty","day","scheduled","at","status"}};
 static String b64(byte[] b){return Base64.encodeToString(b,Base64.NO_WRAP);}
 static byte[] decode(String s){return Base64.decode(s,Base64.NO_WRAP);}
 static JSONObject request(String method,String path,String token,JSONObject body,String prefer)throws Exception{
  HttpURLConnection c=(HttpURLConnection)new URL(URL+path).openConnection();
  try{c.setInstanceFollowRedirects(false);c.setConnectTimeout(15000);c.setReadTimeout(20000);c.setRequestMethod(method);c.setRequestProperty("apikey",KEY);if(token!=null)c.setRequestProperty("Authorization","Bearer "+token);if(prefer!=null)c.setRequestProperty("Prefer",prefer);
   if(body!=null){byte[] bytes=body.toString().getBytes(StandardCharsets.UTF_8);if(bytes.length>MAX+8192)throw new IOException("Backup exceeds size limit");c.setDoOutput(true);c.setRequestProperty("Content-Type","application/json");try(OutputStream o=c.getOutputStream()){o.write(bytes);}}
   int status=c.getResponseCode();if(status<200||status>=300)throw new IOException("Cloud request failed (HTTP "+status+"). Check account and connection.");
   ByteArrayOutputStream out=new ByteArrayOutputStream();try(InputStream in=c.getInputStream()){byte[] buf=new byte[4096];int n;while((n=in.read(buf))!=-1){if(out.size()+n>MAX+16384)throw new IOException("Cloud response too large");out.write(buf,0,n);}}
   String s=new String(out.toByteArray(),StandardCharsets.UTF_8);return s.trim().startsWith("[")?new JSONObject().put("rows",new JSONArray(s)):s.trim().isEmpty()?new JSONObject():new JSONObject(s);
  }finally{c.disconnect();}
 }
 static JSONObject login(String email,String password,boolean register)throws Exception{return request("POST",register?"/auth/v1/signup":"/auth/v1/token?grant_type=password",null,new JSONObject().put("email",email).put("password",password),null);}
 static void logout(JSONObject session)throws Exception{request("POST","/auth/v1/logout?scope=local",token(session),null,null);}
 static String owner(JSONObject session)throws Exception{return UUID.fromString(session.getJSONObject("user").getString("id")).toString();}
 static String token(JSONObject session)throws Exception{return session.getString("access_token");}
 static JSONObject snapshot(SQLiteDatabase db)throws Exception{JSONObject obj=new JSONObject().put("version",1);db.beginTransaction();try{for(int i=0;i<TABLES.length;i++){JSONArray a=new JSONArray();try(Cursor c=db.query(TABLES[i],COLS[i],null,null,null,null,"id")){while(c.moveToNext()){JSONObject row=new JSONObject();for(int j=0;j<COLS[i].length;j++){Object v;switch(c.getType(j)){case Cursor.FIELD_TYPE_NULL:v=JSONObject.NULL;break;case Cursor.FIELD_TYPE_INTEGER:v=c.getLong(j);break;case Cursor.FIELD_TYPE_FLOAT:v=c.getDouble(j);break;default:v=c.getString(j);}row.put(COLS[i][j],v);}a.put(row);}}obj.put(TABLES[i],a);}db.setTransactionSuccessful();}finally{db.endTransaction();}return obj;}
 static byte[] crypt(int mode,char[] pass,byte[] salt,byte[] iv,byte[] input,String owner)throws Exception{PBEKeySpec spec=new PBEKeySpec(pass,salt,ROUNDS,256);byte[] key=null;try{key=SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(mode,new SecretKeySpec(key,"AES"),new GCMParameterSpec(128,iv));cipher.updateAAD(("My120Backup-v1:"+owner).getBytes(StandardCharsets.UTF_8));return cipher.doFinal(input);}finally{spec.clearPassword();if(key!=null)Arrays.fill(key,(byte)0);}}
 static String encrypt(JSONObject obj,char[] pass,String owner)throws Exception{byte[] salt=new byte[16],iv=new byte[12];SecureRandom rng=new SecureRandom();rng.nextBytes(salt);rng.nextBytes(iv);byte[] plain=obj.toString().getBytes(StandardCharsets.UTF_8);try{if(plain.length>1500000)throw new IOException("Backup too large");return new JSONObject().put("v",1).put("salt",b64(salt)).put("iv",b64(iv)).put("ciphertext",b64(crypt(Cipher.ENCRYPT_MODE,pass,salt,iv,plain,owner))).toString();}finally{Arrays.fill(plain,(byte)0);}}
 static JSONObject decrypt(String envelope,char[] pass,String owner)throws Exception{if(envelope.length()>MAX)throw new IOException("Backup too large");JSONObject e=new JSONObject(envelope);if(e.getInt("v")!=1)throw new IOException("Unsupported backup version");byte[] salt=decode(e.getString("salt")),iv=decode(e.getString("iv"));if(salt.length!=16||iv.length!=12)throw new IOException("Invalid backup");byte[] plain=crypt(Cipher.DECRYPT_MODE,pass,salt,iv,decode(e.getString("ciphertext")),owner);try{JSONObject o=new JSONObject(new String(plain,StandardCharsets.UTF_8));if(o.getInt("version")!=1)throw new IOException("Unsupported snapshot");for(String t:TABLES)o.getJSONArray(t);return o;}finally{Arrays.fill(plain,(byte)0);}}
 static void upload(JSONObject session,String envelope)throws Exception{if(envelope.length()>MAX)throw new IOException("Backup too large");request("POST","/rest/v1/native_encrypted_backups?on_conflict=user_id",token(session),new JSONObject().put("user_id",owner(session)).put("format_version",1).put("envelope",envelope).put("updated_at",java.time.Instant.now().toString()),"resolution=merge-duplicates,return=minimal");}
 static JSONObject download(JSONObject session)throws Exception{JSONArray rows=request("GET","/rest/v1/native_encrypted_backups?select=envelope,updated_at&user_id=eq."+owner(session),token(session),null,null).getJSONArray("rows");if(rows.length()!=1)throw new IOException("No backup found");return rows.getJSONObject(0);}
 static JSONObject refresh(String refresh)throws Exception{return request("POST","/auth/v1/token?grant_type=refresh_token",null,new JSONObject().put("refresh_token",refresh),null);}
 static String conditionalUpload(JSONObject session,String expected,String envelope)throws Exception{
  if(envelope.length()>MAX)throw new IOException("Backup too large");
  String next=java.time.Instant.now().toString();
  String filter=java.net.URLEncoder.encode(expected,"UTF-8");
  JSONObject body=new JSONObject().put("envelope",envelope).put("updated_at",next).put("format_version",1);
  JSONArray rows=request("PATCH","/rest/v1/native_encrypted_backups?user_id=eq."+owner(session)+"&updated_at=eq."+filter+"&select=updated_at",token(session),body,"return=representation").getJSONArray("rows");
  if(rows.length()!=1)throw new IOException("Cloud backup changed; automatic upload paused.");
  return rows.getJSONObject(0).getString("updated_at");
 }
 static void delete(JSONObject session)throws Exception{request("DELETE","/rest/v1/native_encrypted_backups?user_id=eq."+owner(session),token(session),null,"return=minimal");}
 static boolean rejectsTag(String envelope,char[] pass,String owner)throws Exception{
  try{decrypt(envelope,pass,owner);return false;}catch(AEADBadTagException expected){return true;}
 }
 static String flip(String envelope,String field,int index)throws Exception{
  JSONObject copy=new JSONObject(envelope);byte[] b=decode(copy.getString(field));b[index<0?b.length-1:index]^=1;return copy.put(field,b64(b)).toString();
 }
 static JSONObject securitySelfTest()throws Exception{
  char[] pass="My120 synthetic test only 2026".toCharArray(),wrong="Different synthetic passphrase".toCharArray();
  String owner=UUID.randomUUID().toString();JSONObject data=new JSONObject().put("version",1);
  for(String table:TABLES)data.put(table,new JSONArray());
  data.getJSONArray("bp").put(new JSONObject().put("id",1).put("at","2026-01-01 09:00:00").put("sys",120).put("dia",80).put("pulse",70).put("notes","Synthetic"));
  JSONArray checks=new JSONArray();
  try{
   String e=encrypt(data,pass,owner),second=encrypt(data,pass,owner);
   checks.put(new JSONObject().put("name","Original backup round-trip").put("pass",same(data,decrypt(e,pass,owner))));
   JSONObject firstJson=new JSONObject(e),secondJson=new JSONObject(second);
   checks.put(new JSONObject().put("name","Fresh salt and nonce for each encryption").put("pass",!firstJson.getString("salt").equals(secondJson.getString("salt"))&&!firstJson.getString("iv").equals(secondJson.getString("iv"))));
   checks.put(new JSONObject().put("name","Modified ciphertext rejected").put("pass",rejectsTag(flip(e,"ciphertext",0),pass,owner)));
   checks.put(new JSONObject().put("name","Modified authentication tag rejected").put("pass",rejectsTag(flip(e,"ciphertext",-1),pass,owner)));
   checks.put(new JSONObject().put("name","Modified nonce rejected").put("pass",rejectsTag(flip(e,"iv",0),pass,owner)));
   checks.put(new JSONObject().put("name","Modified salt rejected").put("pass",rejectsTag(flip(e,"salt",0),pass,owner)));
   checks.put(new JSONObject().put("name","Wrong account binding rejected").put("pass",rejectsTag(e,pass,UUID.randomUUID().toString())));
   checks.put(new JSONObject().put("name","Wrong recovery passphrase rejected").put("pass",rejectsTag(e,wrong,owner)));
   boolean unsupported=false;try{decrypt(new JSONObject(e).put("v",99).toString(),pass,owner);}catch(IOException expected){unsupported=true;}
   checks.put(new JSONObject().put("name","Unsupported backup version rejected").put("pass",unsupported));
   boolean malformed=false;try{decrypt(new JSONObject(e).put("iv",b64(new byte[4])).toString(),pass,owner);}catch(IOException expected){malformed=true;}
   checks.put(new JSONObject().put("name","Invalid nonce length rejected").put("pass",malformed));
   int passed=0;for(int i=0;i<checks.length();i++)if(checks.getJSONObject(i).getBoolean("pass"))passed++;
   return new JSONObject().put("checks",checks).put("passed",passed).put("total",checks.length());
  }finally{Arrays.fill(pass,'\0');Arrays.fill(wrong,'\0');}
 }
 static boolean same(Object a,Object b)throws Exception{
  if(a==b)return true;if(a==null||b==null||a==JSONObject.NULL||b==JSONObject.NULL)return false;
  if(a instanceof JSONObject&&b instanceof JSONObject){JSONObject x=(JSONObject)a,y=(JSONObject)b;if(x.length()!=y.length())return false;Iterator<String> keys=x.keys();while(keys.hasNext()){String k=keys.next();if(!y.has(k)||!same(x.get(k),y.get(k)))return false;}return true;}
  if(a instanceof JSONArray&&b instanceof JSONArray){JSONArray x=(JSONArray)a,y=(JSONArray)b;if(x.length()!=y.length())return false;for(int i=0;i<x.length();i++)if(!same(x.get(i),y.get(i)))return false;return true;}
  if(a instanceof Number&&b instanceof Number)return new java.math.BigDecimal(a.toString()).compareTo(new java.math.BigDecimal(b.toString()))==0;
  return a.equals(b);
 }
 static JSONObject compare(JSONObject remote,JSONObject local,String updated)throws Exception{
  JSONArray sections=new JSONArray();boolean all=true;
  for(String table:TABLES){JSONArray r=remote.getJSONArray(table),l=local.getJSONArray(table);boolean match=same(r,l);all&=match;sections.put(new JSONObject().put("section",table).put("cloud",r.length()).put("local",l.length()).put("match",match));}
  boolean preferences=same(remote.opt("preferences"),local.opt("preferences"));all&=preferences;
  return new JSONObject().put("sections",sections).put("preferencesMatch",preferences).put("allMatch",all).put("updatedAt",updated);
 }
 static void createSchema(SQLiteDatabase d){
 d.execSQL("CREATE TABLE bp(id INTEGER PRIMARY KEY,at TEXT NOT NULL,sys INTEGER NOT NULL,dia INTEGER NOT NULL,pulse INTEGER,notes TEXT)");
 d.execSQL("CREATE TABLE med(id INTEGER PRIMARY KEY,name TEXT NOT NULL,dose TEXT NOT NULL,qty REAL NOT NULL,stock REAL NOT NULL,capacity REAL NOT NULL,time TEXT NOT NULL)");
 d.execSQL("CREATE TABLE intake(id INTEGER PRIMARY KEY,med INTEGER NOT NULL,name TEXT,dose TEXT,qty REAL,day TEXT,scheduled TEXT,at TEXT,status TEXT,UNIQUE(med,day,scheduled))");
 }
 static JSONObject rehearse(JSONObject source,String updated)throws Exception{
  SQLiteDatabase scratch=SQLiteDatabase.create(null);
  try{
   createSchema(scratch);
   restore(scratch,source);
   JSONObject recovered=snapshot(scratch);
   JSONArray results=new JSONArray();boolean all=true;int count=0;
   for(String table:TABLES){JSONArray a=source.getJSONArray(table),b=recovered.getJSONArray(table);boolean match=same(a,b);all&=match;count+=b.length();results.put(new JSONObject().put("section",table).put("cloud",a.length()).put("restored",b.length()).put("match",match));}
   boolean repeatBlocked=false;
   if(count>0){try{restore(scratch,source);}catch(IOException expected){repeatBlocked=true;}}
   boolean unchanged=same(recovered,snapshot(scratch));
   boolean rollback=false;SQLiteDatabase negative=SQLiteDatabase.create(null);
   try{createSchema(negative);JSONObject invalid=new JSONObject(source.toString());invalid.getJSONArray("intake").put(new JSONObject());try{restore(negative,invalid);}catch(JSONException expected){rollback=empty(negative);}}finally{negative.close();}
   return new JSONObject().put("sections",results).put("allMatch",all&&count>0&&repeatBlocked&&unchanged&&rollback).put("repeatBlocked",repeatBlocked).put("scratchUnchanged",unchanged).put("rollbackPassed",rollback).put("preferencesPresent",source.optJSONObject("preferences")!=null).put("updatedAt",updated).put("records",count);
  }finally{scratch.close();}
 }
 static boolean empty(SQLiteDatabase db){for(String t:TABLES)try(Cursor c=db.rawQuery("SELECT 1 FROM "+t+" LIMIT 1",null)){if(c.moveToFirst())return false;}return true;}
 static void restore(SQLiteDatabase db,JSONObject obj)throws Exception{db.beginTransaction();try{if(!empty(db))throw new IOException("Restore requires an empty local database");for(int i=0;i<TABLES.length;i++){JSONArray a=obj.getJSONArray(TABLES[i]);if(a.length()>50000)throw new IOException("Too many records");for(int k=0;k<a.length();k++){JSONObject r=a.getJSONObject(k);ContentValues cv=new ContentValues();for(String col:COLS[i]){Object v=r.get(col);if(v==JSONObject.NULL)cv.putNull(col);else if(v instanceof Integer||v instanceof Long)cv.put(col,((Number)v).longValue());else if(v instanceof Number)cv.put(col,((Number)v).doubleValue());else if(v instanceof String)cv.put(col,(String)v);else throw new IOException("Invalid record");}db.insertOrThrow(TABLES[i],null,cv);}}db.setTransactionSuccessful();}finally{db.endTransaction();}}
}
