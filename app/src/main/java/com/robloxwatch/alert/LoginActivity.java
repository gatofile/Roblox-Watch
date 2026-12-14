package com.robloxwatch.alert;
import android.app.Activity;
import android.os.Bundle;
import android.webkit.*;
import android.widget.*;
import android.graphics.Color;
public final class LoginActivity extends Activity {
 private WebView web; private Button connect; private boolean verifying;
 @Override public void onCreate(Bundle b){
  super.onCreate(b); LinearLayout root=new LinearLayout(this); root.setOrientation(1); root.setPadding(16,16,16,16); root.setBackgroundColor(Color.rgb(14,20,24));
  TextView note=new TextView(this); note.setText("Sign in on Roblox below. Your session is encrypted and stays on this device. Never share your session cookie."); note.setTextColor(Color.WHITE); note.setTextSize(15); root.addView(note);
  web=new WebView(this); web.getSettings().setJavaScriptEnabled(true); web.getSettings().setDomStorageEnabled(true); CookieManager.getInstance().setAcceptCookie(true);
  web.setWebChromeClient(new WebChromeClient()); web.setWebViewClient(new WebViewClient(){
   @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){String h=r.getUrl().getHost();return h==null||!(h.equals("roblox.com")||h.endsWith(".roblox.com"));}
  });
  root.addView(web,new LinearLayout.LayoutParams(-1,0,1)); connect=new Button(this); connect.setText("I've signed in — connect account"); connect.setOnClickListener(v->connect()); root.addView(connect);
  setContentView(root); web.loadUrl("https://www.roblox.com/login");
 }
 private void connect(){
  if(verifying)return; String all=CookieManager.getInstance().getCookie("https://www.roblox.com"); String cookie=null;
  if(all!=null)for(String p:all.split(";")){String t=p.trim();if(t.startsWith(".ROBLOSECURITY=")){cookie=t.substring(".ROBLOSECURITY=".length());break;}}
  if(cookie==null||cookie.isEmpty()){Toast.makeText(this,"Sign in to Roblox first.",Toast.LENGTH_LONG).show();return;}
  final String session=cookie; verifying=true; connect.setEnabled(false);
  new Thread(()->{try{
   SessionStore.save(this,session); PresenceApi.Account u=PresenceApi.authenticatedUser(this);
   runOnUiThread(()->{getSharedPreferences("watch_settings",MODE_PRIVATE).edit().putLong("signed_in_user_id",u.id).putString("signed_in_username",u.username).apply(); Toast.makeText(this,"Connected as @"+u.username,Toast.LENGTH_LONG).show();setResult(RESULT_OK);finish();});
  }catch(Exception e){SessionStore.clear(this);runOnUiThread(()->{verifying=false;connect.setEnabled(true);Toast.makeText(this,"Roblox login could not be verified: "+e.getMessage(),Toast.LENGTH_LONG).show();});}}).start();
 }
 @Override public void onBackPressed(){if(web!=null&&web.canGoBack())web.goBack();else super.onBackPressed();}
 @Override protected void onDestroy(){if(web!=null){web.stopLoading();web.destroy();web=null;}super.onDestroy();}
}