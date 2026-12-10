package com.my120.nativeapp;
import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import java.security.KeyStore;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.UUID;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.AEADBadTagException;
import javax.crypto.spec.GCMParameterSpec;
import org.json.JSONObject;

final class CloudVault {
 static final String ALIAS="my120.cloud.vault.v1", PREF="my120_cloud_vault";
 private static KeyStore store()throws Exception{KeyStore k=KeyStore.getInstance("AndroidKeyStore");k.load(null);return k;}
 private static SecretKey key(String alias,boolean create)throws Exception{
  KeyStore k=store();if(k.containsAlias(alias))return (SecretKey)k.getKey(alias,null);
  if(!create)throw new java.security.KeyStoreException("Credential key unavailable");
  KeyGenerator g=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
  g.init(new KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT).setKeySize(256).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setRandomizedEncryptionRequired(true).build());
  return g.generateKey();
 }
 static String seal(String alias,byte[] data,String owner)throws Exception{
  Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,key(alias,true));c.updateAAD(("My120Vault-v1:"+owner).getBytes(StandardCharsets.UTF_8));
  return new JSONObject().put("v",1).put("iv",CloudBackup.b64(c.getIV())).put("data",CloudBackup.b64(c.doFinal(data))).toString();
 }
 static byte[] open(String alias,String envelope,String owner)throws Exception{
  JSONObject e=new JSONObject(envelope);if(e.getInt("v")!=1)throw new java.io.IOException("Unsupported vault");byte[] iv=CloudBackup.decode(e.getString("iv"));if(iv.length!=12)throw new java.io.IOException("Invalid vault");
  Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.DECRYPT_MODE,key(alias,false),new GCMParameterSpec(128,iv));c.updateAAD(("My120Vault-v1:"+owner).getBytes(StandardCharsets.UTF_8));return c.doFinal(CloudBackup.decode(e.getString("data")));
 }
 static SharedPreferences prefs(Context c){return c.getSharedPreferences(PREF,Context.MODE_PRIVATE);}
 static synchronized void save(Context c,String owner,JSONObject credential)throws Exception{
  byte[] bytes=credential.toString().getBytes(StandardCharsets.UTF_8);try{String e=seal(ALIAS,bytes,owner);if(!prefs(c).edit().putString("owner",owner).putString("sealed",e).commit())throw new java.io.IOException("Vault write failed");}finally{Arrays.fill(bytes,(byte)0);}
 }
 static synchronized JSONObject load(Context c,String owner)throws Exception{
  if(!owner.equals(prefs(c).getString("owner","")))throw new java.io.IOException("Vault account mismatch");
  String e=prefs(c).getString("sealed",null);if(e==null)throw new java.io.IOException("Vault unavailable");
  byte[] bytes=open(ALIAS,e,owner);try{return new JSONObject(new String(bytes,StandardCharsets.UTF_8));}finally{Arrays.fill(bytes,(byte)0);}
 }
 static synchronized void clear(Context c)throws Exception{store().deleteEntry(ALIAS);if(!prefs(c).edit().clear().commit())throw new java.io.IOException("Vault removal failed");}
 static JSONObject selfTest()throws Exception{
  String alias="my120.cloud.test."+UUID.randomUUID(),owner=UUID.randomUUID().toString();
  byte[] sample="Synthetic credential only".getBytes(StandardCharsets.UTF_8);
  try{
   String a=seal(alias,sample,owner),b=seal(alias,sample,owner);
   byte[] plain=open(alias,a,owner);boolean roundtrip=Arrays.equals(sample,plain);Arrays.fill(plain,(byte)0);
   boolean unique=!new JSONObject(a).getString("iv").equals(new JSONObject(b).getString("iv"));
   boolean nonexportable=key(alias,false).getEncoded()==null;
   boolean wrong=false;try{open(alias,a,"wrong-account");}catch(AEADBadTagException expected){wrong=true;}
   JSONObject corrupt=new JSONObject(a);byte[] bits=CloudBackup.decode(corrupt.getString("data"));bits[0]^=1;corrupt.put("data",CloudBackup.b64(bits));
   boolean tamper=false;try{open(alias,corrupt.toString(),owner);}catch(AEADBadTagException expected){tamper=true;}
   store().deleteEntry(alias);boolean removed=false;try{open(alias,a,owner);}catch(java.security.KeyStoreException expected){removed=true;}
   return new JSONObject().put("roundtrip",roundtrip).put("unique",unique).put("nonexportable",nonexportable).put("wrong",wrong).put("tamper",tamper).put("removed",removed);
  }finally{Arrays.fill(sample,(byte)0);store().deleteEntry(alias);}
 }
}
