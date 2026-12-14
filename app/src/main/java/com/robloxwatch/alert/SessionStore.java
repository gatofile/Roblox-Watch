package com.robloxwatch.alert;
import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.nio.ByteBuffer;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
final class SessionStore {
 private static final String PREFS="roblox_session", VALUE="encrypted_cookie", ALIAS="RobloxWatchSessionKey";
 static void save(Context c,String cookie)throws Exception{
  Cipher x=Cipher.getInstance("AES/GCM/NoPadding"); x.init(Cipher.ENCRYPT_MODE,key()); byte[] iv=x.getIV();
  byte[] enc=x.doFinal(cookie.getBytes(java.nio.charset.StandardCharsets.UTF_8));
  prefs(c).edit().putString(VALUE,Base64.encodeToString(ByteBuffer.allocate(iv.length+enc.length).put(iv).put(enc).array(),Base64.NO_WRAP)).apply();
 }
 static String get(Context c)throws Exception{
  String s=prefs(c).getString(VALUE,null); if(s==null)return null;
  byte[] d=Base64.decode(s,Base64.NO_WRAP); ByteBuffer b=ByteBuffer.wrap(d); byte[] iv=new byte[12]; b.get(iv);
  byte[] enc=new byte[b.remaining()]; b.get(enc); Cipher x=Cipher.getInstance("AES/GCM/NoPadding");
  x.init(Cipher.DECRYPT_MODE,key(),new GCMParameterSpec(128,iv));
  return new String(x.doFinal(enc),java.nio.charset.StandardCharsets.UTF_8);
 }
 static void clear(Context c){prefs(c).edit().remove(VALUE).apply();}
 private static SharedPreferences prefs(Context c){return c.getSharedPreferences(PREFS,Context.MODE_PRIVATE);}
 private static SecretKey key()throws Exception{
  KeyStore s=KeyStore.getInstance("AndroidKeyStore"); s.load(null); if(s.containsAlias(ALIAS))return(SecretKey)s.getKey(ALIAS,null);
  KeyGenerator g=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
  g.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
   .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
   .setRandomizedEncryptionRequired(true).build()); return g.generateKey();
 }
}