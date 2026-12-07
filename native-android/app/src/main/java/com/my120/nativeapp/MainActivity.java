package com.my120.nativeapp;
import android.app.*;import android.os.*;import android.content.*;import android.content.res.Configuration;import android.database.Cursor;import android.database.sqlite.*;import android.graphics.*;import android.graphics.drawable.GradientDrawable;import android.net.Uri;import android.view.*;import android.widget.*;import java.util.*;import java.time.*;import java.time.format.*;import java.io.*;import android.graphics.pdf.PdfDocument;

public class MainActivity extends Activity {
 int BLUE=0xff4276d9,INK=0xff26354d,BG=0xfff5f8ff,PALE=0xffdce8fc,SURFACE=Color.WHITE,GREEN=0xff27855f,ORANGE=0xffa75b25,MUTED=0xff536782; boolean dark=false; PulseAssets pulseAssets; String pendingPulse="wave"; int previewSkin=-1;
 SQLiteDatabase db; LinearLayout root,body,nav; ScrollView scroll; String tab="Home"; int period=30; boolean allBP=false,allMeds=false; private boolean splashActive=false; private boolean unlocked=false,authBusy=false; private long stoppedAt=-1; private Runnable credentialAction; private android.os.CancellationSignal authCancel; private final Set<Dialog> openDialogs=new HashSet<>(); private final Handler splashHandler=new Handler(Looper.getMainLooper()); final String[] tabs={"Home","Meds","Routine","Insights","Streak","Reports"};
 int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
 String today(){return LocalDate.now().toString();} String now(){return LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));}
 @Override public void onCreate(Bundle b){super.onCreate(b);pulseAssets=new PulseAssets(this);applyAppearance();getWindow().setFlags(WindowManager.LayoutParams.FLAG_SECURE,WindowManager.LayoutParams.FLAG_SECURE);db=new SQLiteOpenHelper(this,"my120-local.db",null,1){public void onCreate(SQLiteDatabase d){d.execSQL("CREATE TABLE bp(id INTEGER PRIMARY KEY,at TEXT NOT NULL,sys INTEGER NOT NULL,dia INTEGER NOT NULL,pulse INTEGER,notes TEXT)");d.execSQL("CREATE TABLE med(id INTEGER PRIMARY KEY,name TEXT NOT NULL,dose TEXT NOT NULL,qty REAL NOT NULL,stock REAL NOT NULL,capacity REAL NOT NULL,time TEXT NOT NULL)");d.execSQL("CREATE TABLE intake(id INTEGER PRIMARY KEY,med INTEGER NOT NULL,name TEXT,dose TEXT,qty REAL,day TEXT,scheduled TEXT,at TEXT,status TEXT,UNIQUE(med,day,scheduled))");}public void onUpgrade(SQLiteDatabase d,int o,int n){}}.getWritableDatabase();if(b!=null){tab=b.getString("tab","Home");show();}else{acceptReminderIntent(getIntent());launchSplash();}}

 void acceptReminderIntent(Intent i){if(i==null)return;String destination=i.getStringExtra("reminderTab");if("BP".equals(destination))tab="Home";else if("Routine".equals(destination))tab="Routine";i.removeExtra("reminderTab");}
 @Override protected void onNewIntent(Intent i){super.onNewIntent(i);setIntent(i);acceptReminderIntent(i);lockNow();}
 @Override public void onSaveInstanceState(Bundle b){b.putString("tab",tab);super.onSaveInstanceState(b);}
 @Override public void onConfigurationChanged(Configuration c){super.onConfigurationChanged(c);applyAppearance();if(!splashActive)show();}
 @Override protected void onDestroy(){splashHandler.removeCallbacksAndMessages(null);if(authCancel!=null)authCancel.cancel();credentialAction=null;closeDialogs();super.onDestroy();}


 class TrackedBuilder extends AlertDialog.Builder{
  TrackedBuilder(){super(MainActivity.this,dark?android.R.style.Theme_Material_Dialog_Alert:android.R.style.Theme_Material_Light_Dialog_Alert);}
  @Override public AlertDialog create(){AlertDialog d=super.create();track(d);return d;}
 }
 void track(Dialog d){openDialogs.add(d);d.setOnDismissListener(x->openDialogs.remove(d));}
 void closeDialogs(){for(Dialog d:new ArrayList<>(openDialogs))d.dismiss();openDialogs.clear();}
 long lockDelay(){return getPreferences(MODE_PRIVATE).getLong("lockDelay",0);}
 @Override protected void onStop(){super.onStop();stoppedAt=SystemClock.elapsedRealtime();if(!authBusy&&lockDelay()==0)lockNow();}
 @Override protected void onResume(){super.onResume();if(!authBusy&&stoppedAt>=0&&SystemClock.elapsedRealtime()-stoppedAt>=lockDelay())lockNow();stoppedAt=-1;if(unlocked){syncReminders();if(!setupComplete()&&!splashActive)showOnboarding();}}
 void lockNow(){unlocked=false;closeDialogs();if(!splashActive&&!isFinishing()&&!isDestroyed())showLocked();}
 boolean deviceSecure(){KeyguardManager km=getSystemService(KeyguardManager.class);return km!=null&&km.isDeviceSecure();}
 void showLocked(){applyAppearance();
  LinearLayout page=vertical();page.setGravity(Gravity.CENTER);page.setPadding(dp(28),dp(24),dp(28),dp(24));page.setBackgroundColor(BG);setContentView(page);
  TextView title=text("My120 Hub",36,BLUE,true);title.setGravity(Gravity.CENTER);page.addView(title);
  TextView tag=text("Know your numbers.",16,INK,false);tag.setGravity(Gravity.CENTER);page.addView(tag);
  LinearLayout box=card(page,"Your health records are locked");add(box,"Unlock using your device's secure authentication.",15,false);
  action(box,"Unlock My120 Hub",()->authenticate("Unlock My120 Hub",()->{unlocked=true;syncReminders();show();}));
  if(!deviceSecure()){add(box,"Set a device PIN, password or pattern in Android security settings first.",14,true);action(box,"Open device security settings",()->startActivity(new Intent(android.provider.Settings.ACTION_SECURITY_SETTINGS)));}
 }
 void authenticate(String title,Runnable success){
  if(authBusy)return;
  if(!deviceSecure()){toast("Set a secure device screen lock first.");return;}
  authBusy=true;
  if(Build.VERSION.SDK_INT>=30){
   try{
    authCancel=new android.os.CancellationSignal();
    android.hardware.biometrics.BiometricPrompt prompt=new android.hardware.biometrics.BiometricPrompt.Builder(this).setTitle(title).setSubtitle("Confirm your identity to protect your health records").setAllowedAuthenticators(android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG|android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL).build();
    prompt.authenticate(authCancel,getMainExecutor(),new android.hardware.biometrics.BiometricPrompt.AuthenticationCallback(){
     @Override public void onAuthenticationSucceeded(android.hardware.biometrics.BiometricPrompt.AuthenticationResult result){authBusy=false;authCancel=null;if(!isFinishing()&&!isDestroyed()){stoppedAt=-1;success.run();}}
     @Override public void onAuthenticationError(int code,CharSequence message){authBusy=false;authCancel=null;if(!isFinishing()&&!isDestroyed()){if(stoppedAt>=0&&SystemClock.elapsedRealtime()-stoppedAt>=lockDelay())lockNow();toast("Authentication not completed.");}}
    });
   }catch(Exception e){authBusy=false;authCancel=null;toast("Unable to authenticate. Try again.");}
  }else{
   try{KeyguardManager km=getSystemService(KeyguardManager.class);Intent intent=km.createConfirmDeviceCredentialIntent(title,"Confirm your device screen lock");if(intent==null)throw new IllegalStateException();credentialAction=success;startActivityForResult(intent,1201);}catch(Exception e){credentialAction=null;authBusy=false;toast("Unable to authenticate.");}
  }
 }
 @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(request==1202){if(result==RESULT_OK&&data!=null&&data.getData()!=null){try{pulseAssets.importPack(data.getData());pendingPulse="wave";toast("Pulse animation pack installed.");}catch(Exception ex){toast("Unable to import the animation pack. Select the original My120 ZIP.");}}show();return;}if(request==1201){authBusy=false;Runnable pending=credentialAction;credentialAction=null;if(result==RESULT_OK&&pending!=null&&!isFinishing()){stoppedAt=-1;pending.run();}else{lockNow();toast("Authentication not completed.");}}}
 void authorizeExport(String format){authenticate("Confirm report sharing",()->{if(unlocked)export(format);});}
 void privacy(){
  LinearLayout c=card(body,"MyPrivacy");add(c,"Device security · Offline mode",16,true);add(c,"Device authentication is required when opening My120 and before sharing reports. Screenshot protection is enabled.",14,false);
  add(c,"Automatic lock after leaving the app",16,true);long delay=lockDelay();String[] labels={"Immediately","1 minute","5 minutes","15 minutes"};long[] times={0,60000,300000,900000};
  for(int i=0;i<times.length;i++){final long choice=times[i];action(c,(delay==choice?"✓ ":"")+labels[i],()->authenticate("Confirm security settings",()->{getPreferences(MODE_PRIVATE).edit().putLong("lockDelay",choice).apply();show();}));}
  action(c,"Lock My120 now",()->lockNow());add(c,"Account login, encrypted database and cloud sync are not yet implemented. Shared reports are not password-encrypted.",12,false);
 }

 private static final long AWAKENING_MS=3000L;
 void finishAwakening(){
  if(!splashActive||isFinishing()||isDestroyed())return;
  splashActive=false;splashHandler.removeCallbacksAndMessages(null);show();
 }
 void launchSplash(){applyAppearance();
  if(!android.animation.ValueAnimator.areAnimatorsEnabled()){show();return;}
  splashActive=true;PulseSplash screen=new PulseSplash();
  screen.setContentDescription("My120 Hub. Know your numbers. Tap to skip introduction.");
  screen.setOnClickListener(v->finishAwakening());screen.setFocusable(true);
  setContentView(screen);splashHandler.postDelayed(()->finishAwakening(),AWAKENING_MS);
 }
 class PulseSplash extends View{
  final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
  final long started=SystemClock.uptimeMillis();
  PulseSplash(){super(MainActivity.this);setBackgroundColor(BG);}
  float clamp(float x){return Math.max(0f,Math.min(1f,x));}
  float smooth(float x){float k=clamp(x);return k*k*(3-2*k);}
  void circle(Canvas c,float x,float y,float radius,int color,int alpha){p.setStyle(Paint.Style.FILL);p.setColor(color);p.setAlpha(alpha);c.drawCircle(x,y,radius,p);p.setAlpha(255);}
  @Override protected void onDraw(Canvas c){
   super.onDraw(c);
   float w=getWidth(),h=getHeight(),cx=w/2f,cy=h*.40f,unit=Math.min(dp(1),Math.min(w/320f,h/500f));
   float elapsed=Math.min(AWAKENING_MS,SystemClock.uptimeMillis()-started);
   boolean reveal=pulseAssets.available()&&companionEnabled()&&companionMotion();
   float incoming=smooth(elapsed/500f),outgoing=1-smooth((elapsed-2700f)/300f);
   for(int i=0;i<3;i++){
    float phase=((elapsed/1250f)+i/3f)%1f;
    circle(c,cx,cy,(38+phase*75)*unit,BLUE,(int)(48*(1-phase)*incoming*outgoing));
   }
   float materialise=reveal?smooth((elapsed-1100f)/550f):0f;
   float crestSize=44*unit*(.8f+.2f*incoming);
   int crestAlpha=(int)(255*incoming*(1-materialise)*outgoing);
   if(crestAlpha>0){
    c.save();c.translate(cx,cy);c.scale(crestSize/50f,crestSize/50f);
    Path heart=new Path();heart.moveTo(0,44);heart.cubicTo(-13,33,-48,7,-48,-16);heart.cubicTo(-48,-46,-13,-55,0,-29);heart.cubicTo(13,-55,48,-46,48,-16);heart.cubicTo(48,7,13,33,0,44);heart.close();
    p.setStyle(Paint.Style.FILL);p.setColor(0xff4276d9);p.setAlpha(crestAlpha);c.drawPath(heart,p);
    p.setColor(Color.WHITE);p.setAlpha(crestAlpha);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(3.4f);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
    Path ecg=new Path();ecg.moveTo(-32,0);ecg.lineTo(-16,0);ecg.lineTo(-8,-16);ecg.lineTo(4,18);ecg.lineTo(14,0);ecg.lineTo(32,0);c.drawPath(ecg,p);p.setAlpha(255);c.restore();
   }
   if(reveal&&elapsed>1100f){
    float size=(136+72*materialise)*unit;
    int frame=Math.min(15,Math.max(0,(int)((elapsed-1100f)/100f)));
    pulseAssets.draw(c,p,"wave",frame,new RectF(cx-size/2,cy-size/2,cx+size/2,cy+size/2),skin(),(int)(255*materialise*outgoing));
   }
   p.setStyle(Paint.Style.FILL);p.setTypeface(Typeface.create("sans-serif-medium",Typeface.BOLD));p.setTextSize(36*unit);p.setTextAlign(Paint.Align.LEFT);float left=cx-(p.measureText("My")+p.measureText("120 Hub"))/2f;
   int a=(int)(255*smooth(elapsed/650f)*outgoing);p.setColor(INK);p.setAlpha(a);c.drawText("My",left,cy+127*unit,p);float off=p.measureText("My");p.setColor(BLUE);p.setAlpha(a);c.drawText("120 Hub",left+off,cy+127*unit,p);
   p.setTypeface(Typeface.create("sans-serif",Typeface.NORMAL));p.setTextSize(14*unit);p.setTextAlign(Paint.Align.CENTER);p.setColor(MUTED);p.setAlpha(a);c.drawText("Know your numbers.",cx,cy+151*unit,p);
   p.setTextSize(11*unit);p.setAlpha((int)(160*smooth((elapsed-500)/500f)*outgoing));c.drawText("Tap to skip",cx,h-dp(30),p);p.setAlpha(255);
   if(elapsed<AWAKENING_MS&&splashActive&&isShown())postInvalidateOnAnimation();
  }
 }

 LinearLayout vertical(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
 LinearLayout horizontal(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);return l;}
 GradientDrawable bg(int color,int rad){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(rad));return d;}
 TextView text(String s,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);if(bold)t.setTypeface(null,Typeface.BOLD);t.setPadding(0,dp(4),0,dp(4));return t;}
 void add(LinearLayout l,String s,int size,boolean bold){l.addView(text(s,size,INK,bold));}
 Button button(String s,Runnable r){Button b=new Button(this);b.setAllCaps(false);b.setText(s);b.setTextColor(INK);b.setTextSize(14);b.setMinHeight(dp(48));b.setBackground(bg(PALE,12));b.setPadding(dp(8),dp(5),dp(8),dp(5));b.setOnClickListener(v->r.run());return b;}
 void action(LinearLayout l,String s,Runnable r){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(6);l.addView(button(s,r),p);}
 LinearLayout card(LinearLayout l,String title){LinearLayout c=vertical();c.setBackground(bg(SURFACE,18));c.setPadding(dp(16),dp(13),dp(16),dp(13));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(12);l.addView(c,p);if(!title.isEmpty())add(c,title,19,true);return c;}
 void show(){applyAppearance();if(!unlocked){showLocked();return;}if(!setupComplete()){showOnboarding();return;}updateHeroUnlocks();root=vertical();root.setBackgroundColor(BG);root.setPadding(dp(10),dp(8),dp(10),dp(6));setContentView(root);root.addView(text("My120 Hub  ·  Know your numbers.",22,BLUE,true));root.addView(text("Alpha 0.6.1 • fictional test data only",12,INK,false));scroll=new ScrollView(this);scroll.setFillViewport(true);body=vertical();body.setPadding(0,dp(8),0,dp(8));scroll.addView(body);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));buildNavigation();switch(tab){case "Meds":meds();break;case "Routine":routine();break;case "Insights":insights();break;case "Streak":streak();break;case "Reports":reports();break;case "Privacy":privacy();break;case "Settings":settings();break;case "Hero":heroWardrobe();break;default:home();}}

 void goTo(String name){if(name.equals("Hero"))previewSkin=-1;if(name.equals("Home")&&pendingPulse.equals("idle"))pendingPulse="wave";tab=name;allBP=false;allMeds=false;show();}
 void quickLog(){new TrackedBuilder().setTitle("What would you like to log?").setItems(new String[]{"Blood pressure reading","Medication intake"},(d,which)->{if(which==0)entry(-1);else goTo("Routine");}).setNegativeButton("Cancel",null).show();}
 void moreMenu(){new TrackedBuilder().setTitle("More").setItems(new String[]{"MyRoutine","MyStreak","MyReports","MyHero","MySettings","MyPrivacy"},(d,which)->goTo(new String[]{"Routine","Streak","Reports","Hero","Settings","Privacy"}[which])).setNegativeButton("Cancel",null).show();}
 void buildNavigation(){
  nav=horizontal();nav.setGravity(Gravity.CENTER_VERTICAL);nav.setBackground(bg(SURFACE,22));nav.setPadding(dp(4),dp(5),dp(4),dp(5));nav.setElevation(dp(5));
  String[] labels={"Home","Meds","Log","Insights","More"};
  for(String name:labels){
   boolean central=name.equals("Log"),selected=name.equals(tab)||(name.equals("More")&&(tab.equals("Routine")||tab.equals("Streak")||tab.equals("Reports")||tab.equals("Privacy")||tab.equals("Settings")||tab.equals("Hero")));
   LinearLayout item=vertical();item.setGravity(Gravity.CENTER);item.setPadding(dp(2),dp(4),dp(2),dp(4));
   if(selected)item.setBackground(bg(BG,15));
   NavIcon icon=new NavIcon(name,selected);item.addView(icon,new LinearLayout.LayoutParams(dp(central?46:28),dp(central?46:28)));
   TextView label=text(name,11,selected||central?BLUE:MUTED,true);label.setGravity(Gravity.CENTER);label.setPadding(0,dp(2),0,0);item.addView(label,new LinearLayout.LayoutParams(-1,-2));
   item.setContentDescription(central?"Log blood pressure or medication intake":name);item.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);item.setFocusable(true);item.setClickable(true);item.setSelected(selected);
   item.setOnClickListener(v->{if(central)quickLog();else if(name.equals("More"))moreMenu();else goTo(name);});
   nav.addView(item,new LinearLayout.LayoutParams(0,dp(75),1));
  }
  root.addView(nav,new LinearLayout.LayoutParams(-1,-2));
 }
 class NavIcon extends View{
  final String name;final boolean selected;final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
  NavIcon(String n,boolean s){super(MainActivity.this);name=n;selected=s;setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);}
  void line(Canvas c,float a,float b,float d,float e){c.drawLine(a,b,d,e,p);}
  @Override protected void onDraw(Canvas c){super.onDraw(c);c.save();c.scale(getWidth()/48f,getHeight()/48f);p.setColor(selected?BLUE:MUTED);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(3);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
   switch(name){
    case "Log":p.setStyle(Paint.Style.FILL);p.setColor(0xff4276d9);c.drawCircle(24,24,23,p);p.setColor(Color.WHITE);p.setStrokeWidth(3.3f);line(c,14,24,34,24);line(c,24,14,24,34);break;
    case "Home":Path h=new Path();h.moveTo(6,23);h.lineTo(24,8);h.lineTo(42,23);h.moveTo(12,20);h.lineTo(12,40);h.lineTo(36,40);h.lineTo(36,20);h.moveTo(20,40);h.lineTo(20,29);h.lineTo(28,29);h.lineTo(28,40);c.drawPath(h,p);break;
    case "Meds":c.save();c.rotate(-45,24,24);c.drawRoundRect(15,5,33,43,9,9,p);line(c,15,24,33,24);c.restore();break;
    case "Insights":line(c,8,8,8,40);line(c,8,40,41,40);line(c,13,30,23,20);line(c,23,20,30,25);line(c,30,25,41,10);break;
    default:line(c,9,13,39,13);line(c,9,24,39,24);line(c,9,35,39,35);
   }c.restore();
  }
 }
 Cursor q(String sql,String... args){return db.rawQuery(sql,args);}
 String category(int s,int d){if(s>180||d>120)return "Severely high";if(s>=140||d>=90)return "Hypertensive Stage 2";if(s>=130||d>=80)return "Hypertensive Stage 1";if(s<90||d<60)return "Low component";if(s>=120)return "Elevated";return "Normal";}
 String reading(Cursor c){return c.getInt(2)+"/"+c.getInt(3)+" mmHg";}

 boolean companionEnabled(){return getPreferences(MODE_PRIVATE).getBoolean("companion",true);}
 boolean companionMotion(){return getPreferences(MODE_PRIVATE).getBoolean("companionMotion",true)&&android.animation.ValueAnimator.areAnimatorsEnabled();}
 int skin(){int n=getPreferences(MODE_PRIVATE).getInt("skin",0);return n>=0&&n<PulseAssets.SKINS.length&&((unlockedSkins()&(1<<n))!=0)?n:0;}
 int unlockedSkins(){return getPreferences(MODE_PRIVATE).getInt("skinMask",1)|1;}
 int bestMonitoringStreak(){int best=0,current=0;LocalDate previous=null;try(Cursor r=q("SELECT DISTINCT substr(at,1,10) FROM bp ORDER BY 1")){while(r.moveToNext()){LocalDate d;try{d=LocalDate.parse(r.getString(0));}catch(Exception e){continue;}if(d.isAfter(LocalDate.now()))continue;current=previous!=null&&d.equals(previous.plusDays(1))?current+1:1;best=Math.max(best,current);previous=d;}}return best;}
 void updateHeroUnlocks(){int old=unlockedSkins(),mask=old,best=bestMonitoringStreak();for(int i=1;i<PulseAssets.MILESTONES.length;i++)if(best>=PulseAssets.MILESTONES[i])mask|=1<<i;if(mask!=old){getPreferences(MODE_PRIVATE).edit().putInt("skinMask",mask).apply();pendingPulse="victory";toast(personal("Congratulations")+"! New Pulse skin unlocked. Visit MyHero.");}}
 void applyAppearance(){
  String mode=getPreferences(MODE_PRIVATE).getString("appearance","System");dark=mode.equals("Dark")||(mode.equals("System")&&(getResources().getConfiguration().uiMode&Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES);
  BG=dark?0xff101b30:0xfff5f8ff;SURFACE=dark?0xff1d2b43:Color.WHITE;INK=dark?0xffedf3ff:0xff26354d;PALE=dark?0xff304565:0xffdce8fc;BLUE=dark?0xff91b6ff:0xff4276d9;MUTED=dark?0xffb8c9e2:0xff536782;GREEN=dark?0xff72d9ac:0xff27855f;ORANGE=dark?0xffefb47c:0xffa75b25;
  getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);View decor=getWindow().getDecorView();int flags=decor.getSystemUiVisibility();int mask=View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;decor.setSystemUiVisibility(dark?flags&~mask:flags|mask);
 }
 void pickPulsePack(){Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT);intent.addCategory(Intent.CATEGORY_OPENABLE);intent.setType("application/zip");intent.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"application/zip","application/x-zip-compressed","application/octet-stream"});try{startActivityForResult(intent,1202);}catch(Exception e){toast("No file picker available.");}}


 boolean setupComplete(){return getPreferences(MODE_PRIVATE).getBoolean("initialSetupComplete",false);}
 boolean notificationsAllowed(){return getSystemService(NotificationManager.class).areNotificationsEnabled()&&(Build.VERSION.SDK_INT<33||checkSelfPermission("android.permission.POST_NOTIFICATIONS")==android.content.pm.PackageManager.PERMISSION_GRANTED);}
 void saveSetupName(EditText field){getPreferences(MODE_PRIVATE).edit().putString("firstName",val(field).replaceAll("[\\p{Cc}\\p{Cf}]","").trim()).apply();}

 int onboardingStep(){return Math.max(0,Math.min(4,getPreferences(MODE_PRIVATE).getInt("onboardingStep",0)));}
 void moveOnboarding(int step){getPreferences(MODE_PRIVATE).edit().putInt("onboardingStep",Math.max(0,Math.min(4,step))).apply();((android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(getWindow().getDecorView().getWindowToken(),0);showOnboarding();}
 void setupTitle(LinearLayout parent,String title,String subtitle){
  TextView t=text(title,27,INK,true);t.setGravity(Gravity.CENTER);parent.addView(t);TextView sub=text(subtitle,15,MUTED,false);sub.setGravity(Gravity.CENTER);parent.addView(sub);
 }
 void showOnboarding(){
  if(!unlocked){showLocked();return;}
  android.content.SharedPreferences prefs=getPreferences(MODE_PRIVATE);int step=onboardingStep();
  LinearLayout page=vertical();page.setBackgroundColor(BG);page.setPadding(dp(20),dp(18),dp(20),dp(14));setContentView(page);page.setFocusableInTouchMode(true);
  LinearLayout top=horizontal();top.setGravity(Gravity.CENTER_VERTICAL);page.addView(top);top.addView(text("My120 Hub",23,BLUE,true),new LinearLayout.LayoutParams(0,-2,1));top.addView(text("Step "+(step+1)+" of 5",13,MUTED,true));
  LinearLayout progress=horizontal();page.addView(progress);for(int i=0;i<5;i++){View bar=new View(this);bar.setBackground(bg(i<=step?BLUE:PALE,4));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(5),1);lp.setMargins(dp(2),dp(8),dp(2),dp(12));progress.addView(bar,lp);}
  ScrollView sv=new ScrollView(this);sv.setFillViewport(true);LinearLayout content=vertical();content.setPadding(0,dp(6),0,dp(8));sv.addView(content);page.addView(sv,new LinearLayout.LayoutParams(-1,0,1));
  if(step==0){
   if(companionEnabled()&&pulseAssets.available()){PulseAssets.Player pulse=new PulseAssets.Player(this,pulseAssets,0,companionMotion(),false);content.addView(pulse,new LinearLayout.LayoutParams(-1,dp(150)));pulse.post(()->pulse.play("wave"));}
   else{ImageView mark=new ImageView(this);mark.setImageResource(R.drawable.ic_my120);content.addView(mark,new LinearLayout.LayoutParams(-1,dp(100)));}
   setupTitle(content,"Let's get to know you.","Your health journey begins with you.");
   LinearLayout profile=card(content,"What should Pulse call you?");
   EditText name=field(profile,"First name (optional)",firstName(),android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_CAP_WORDS);name.setSingleLine(true);name.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(40)});
   name.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int start,int count,int after){}public void onTextChanged(CharSequence s,int start,int before,int count){saveSetupName(name);}public void afterTextChanged(android.text.Editable e){}});
   add(profile,"Change or remove your name anytime.",12,false);page.requestFocus();
  }else if(step==1){
   ImageView symbol=new ImageView(this);symbol.setImageResource(R.drawable.ic_reminder);symbol.setColorFilter(BLUE);symbol.setPadding(dp(36),dp(24),dp(36),dp(24));content.addView(symbol,new LinearLayout.LayoutParams(-1,dp(120)));
   setupTitle(content,"Enable notifications","Receive reminders to log your readings and medication intake.");
   LinearLayout n=card(content,"");boolean granted=notificationsAllowed();
   Button allow=button(granted?"✓ Notifications allowed":"Allow notifications",()->askNotifications());
   allow.setEnabled(!granted);allow.setBackground(bg(granted?PALE:BLUE,12));allow.setTextColor(granted?INK:(dark?0xff101b30:Color.WHITE));
   n.addView(allow,new LinearLayout.LayoutParams(-1,dp(52)));
   add(content,"Optional. You can enable notifications later.",12,false);
  }else if(step==2){
   ImageView symbol=new ImageView(this);symbol.setImageResource(android.R.drawable.ic_lock_idle_alarm);symbol.setColorFilter(BLUE);symbol.setPadding(dp(36),dp(24),dp(36),dp(24));content.addView(symbol,new LinearLayout.LayoutParams(-1,dp(120)));
   setupTitle(content,"Enable alarms","Help My120 Hub deliver reminders at your selected times.");
   LinearLayout alarms=card(content,"");boolean granted=ReminderReceiver.exact(this);
   Button allow=button(granted?"✓ Alarms allowed":"Allow alarms",()->{if(Build.VERSION.SDK_INT>=31){try{startActivity(new Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,Uri.parse("package:"+getPackageName())));}catch(Exception e){toast("Manage alarm access in Android settings.");}}});
   allow.setEnabled(!granted);allow.setBackground(bg(granted?PALE:BLUE,12));allow.setTextColor(granted?INK:(dark?0xff101b30:Color.WHITE));
   alarms.addView(allow,new LinearLayout.LayoutParams(-1,dp(52)));
   add(content,"Optional. Without precise alarms, reminders may arrive later.",12,false);
  }else if(step==3){
   setupTitle(content,"Build your routine.","Small habits. Every day.");
   for(int i=0;i<2;i++){final int index=i;String key="bpReminder"+i;LinearLayout item=card(content,i==0?"Morning reading":"Evening reading");Switch sw=new Switch(this);sw.setTextColor(INK);sw.setText("Daily reminder");sw.setChecked(prefs.getBoolean(key,false));item.addView(sw);sw.setOnCheckedChangeListener((v,on)->prefs.edit().putBoolean(key,on).apply());action(item,"Time · "+prefs.getString("bpTime"+i,i==0?"07:00":"20:00"),()->reminderTime(index));}
   LinearLayout item=card(content,"Medication reminders");Switch med=new Switch(this);med.setText("Follow MyMeds schedule");med.setTextColor(INK);med.setChecked(prefs.getBoolean("medReminders",false));item.addView(med);med.setOnCheckedChangeListener((v,on)->prefs.edit().putBoolean("medReminders",on).apply());
   add(content,"Change reminders anytime in MyRoutine.",12,false);
  }
  if(step==4){
   setupTitle(content,"Know your target.","Has your doctor recommended a personal BP target?");
   LinearLayout target=card(content,"Doctor-prescribed target");EditText sys=field(target,"Systolic (mmHg)",hasTarget()?""+targetSys():"",2),dia=field(target,"Diastolic (mmHg)",hasTarget()?""+targetDia():"",2);
   add(target,"Enter only the values recommended by your clinician.",13,false);
   action(page,"Save target & complete setup",()->{if(saveTarget(sys,dia))finishSetup();});
   action(page,"Skip for now",()->finishSetup());
  }else{
   Button next=button(((step==1&&!notificationsAllowed())||(step==2&&!ReminderReceiver.exact(this)))?"Not now":"Continue",()->moveOnboarding(step+1));next.setBackground(bg(BLUE,14));next.setTextColor(dark?0xff101b30:Color.WHITE);page.addView(next,new LinearLayout.LayoutParams(-1,dp(52)));
  }
  if(step>0)action(page,"Back",()->moveOnboarding(step-1));
 }
 void finishSetup(){getPreferences(MODE_PRIVATE).edit().putBoolean("initialSetupComplete",true).remove("onboardingStep").apply();tab="Home";syncReminders();show();}
 int targetSys(){return getPreferences(MODE_PRIVATE).getInt("targetSys",0);}
 int targetDia(){return getPreferences(MODE_PRIVATE).getInt("targetDia",0);}
 boolean hasTarget(){return targetSys()>targetDia()&&targetDia()>0;}
 BPTarget assessment(){return new BPTarget(targetSys(),targetDia());}
 String targetText(){return hasTarget()?targetSys()+"/"+targetDia()+" mmHg":"Not configured";}
 boolean saveTarget(EditText sys,EditText dia){try{int a=Integer.parseInt(val(sys)),b=Integer.parseInt(val(dia));if(a<=b||b<=0||a>300||b>200)throw new IllegalArgumentException();getPreferences(MODE_PRIVATE).edit().putInt("targetSys",a).putInt("targetDia",b).apply();return true;}catch(Exception e){toast("Enter valid whole-number systolic and diastolic targets; systolic must exceed diastolic.");return false;}}
 void targetSettings(){LinearLayout l=form();EditText sys=field(l,"Systolic (mmHg)",hasTarget()?""+targetSys():"",2),dia=field(l,"Diastolic (mmHg)",hasTarget()?""+targetDia():"",2);add(l,"Use the target recommended by your clinician. Clinical categories and safety warnings remain unchanged.",13,false);AlertDialog dlg=new TrackedBuilder().setTitle("Doctor-prescribed BP target").setView(l).setNegativeButton("Cancel",null).setNeutralButton("Clear target",(d,w)->{getPreferences(MODE_PRIVATE).edit().remove("targetSys").remove("targetDia").apply();show();}).setPositiveButton("Save",null).create();dlg.show();dlg.getButton(-1).setOnClickListener(v->{if(saveTarget(sys,dia)){dlg.dismiss();show();}});}
 @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] results){super.onRequestPermissionsResult(request,permissions,results);if(request==1301&&unlocked&&!setupComplete())showOnboarding();}
 String firstName(){return getPreferences(MODE_PRIVATE).getString("firstName","");}
 String personal(String words){String n=firstName();return words+(n.isEmpty()?"":", "+n);}
 void profileForm(){LinearLayout l=form();EditText name=field(l,"First name (optional)",firstName(),android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_CAP_WORDS);name.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(40)});new TrackedBuilder().setTitle("MyProfile").setView(l).setNegativeButton("Cancel",null).setPositiveButton("Save",(d,w)->{getPreferences(MODE_PRIVATE).edit().putString("firstName",val(name).replaceAll("[\\p{Cc}\\p{Cf}]","").trim()).apply();show();}).show();}
 void syncReminders(){if(!unlocked||!setupComplete())return;Map<String,String> times=new HashMap<>();android.content.SharedPreferences p=getPreferences(MODE_PRIVATE);for(int i=0;i<2;i++)if(p.getBoolean("bpReminder"+i,false))times.put("bp"+i,p.getString("bpTime"+i,i==0?"07:00":"20:00"));if(p.getBoolean("medReminders",false))try(Cursor r=q("SELECT id,time FROM med")){while(r.moveToNext())times.put("med"+r.getLong(0),r.getString(1));}ReminderReceiver.update(this,times);}
 void askNotifications(){ReminderReceiver.channel(this);if(Build.VERSION.SDK_INT>=33&&checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=android.content.pm.PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},1301);else if(!getSystemService(NotificationManager.class).areNotificationsEnabled())startActivity(new Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE,getPackageName()));}
 void reminderTime(int index){String key="bpTime"+index;LocalTime t=LocalTime.parse(getPreferences(MODE_PRIVATE).getString(key,index==0?"07:00":"20:00"));TimePickerDialog picker=new TimePickerDialog(this,dark?android.R.style.Theme_Material_Dialog_Alert:android.R.style.Theme_Material_Light_Dialog_Alert,(v,h,m)->{getPreferences(MODE_PRIVATE).edit().putString(key,String.format(Locale.US,"%02d:%02d",h,m)).apply();syncReminders();show();},t.getHour(),t.getMinute(),true);track(picker);picker.show();}
 void reminderControls(){LinearLayout c=card(body,"MyRoutine · Reminders");android.content.SharedPreferences p=getPreferences(MODE_PRIVATE);add(c,"Daily reminders follow your device's local time. Choose times that fit your monitoring plan and prescribed medication schedule.",14,false);
 for(int i=0;i<2;i++){final int index=i;String key="bpReminder"+i;Switch sw=new Switch(this);sw.setText((i==0?"Morning":"Evening")+" blood pressure reminder");sw.setTextColor(INK);sw.setChecked(p.getBoolean(key,false));c.addView(sw);sw.setOnCheckedChangeListener((v,on)->{p.edit().putBoolean(key,on).apply();syncReminders();if(on)askNotifications();});action(c,"Set time · "+p.getString("bpTime"+i,i==0?"07:00":"20:00"),()->reminderTime(index));}
 Switch med=new Switch(this);med.setText("Medication reminders");med.setTextColor(INK);med.setChecked(p.getBoolean("medReminders",false));c.addView(med);med.setOnCheckedChangeListener((v,on)->{p.edit().putBoolean("medReminders",on).apply();syncReminders();if(on)askNotifications();});
 action(c,"Notification permissions",()->askNotifications());
 add(c,ReminderReceiver.exact(this)?"Precise alarm permission available. Delivery may still depend on device settings.":"Approximate delivery enabled. Android may delay reminders.",13,false);
 if(Build.VERSION.SDK_INT>=31&&!ReminderReceiver.exact(this))action(c,"Allow precise alarms",()->{try{startActivity(new Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,Uri.parse("package:"+getPackageName())));}catch(Exception e){toast("Open Android settings to manage alarms.");}});
 add(c,"Notifications are private and do not show medicine names, doses or readings. Tap to open your routine after authentication. Reminders are not a guarantee of timely dosing.",12,false);
 }
 void settings(){LinearLayout target=card(body,"My BP Target");add(target,targetText(),18,true);action(target,"Configure doctor-prescribed target",()->targetSettings());LinearLayout profile=card(body,"MyProfile");add(profile,firstName().isEmpty()?"Personalise your greetings with your first name.":personal("Welcome"),16,true);action(profile,"Edit first name",()->profileForm());LinearLayout c=card(body,"MySettings");add(c,"Appearance",17,true);String mode=getPreferences(MODE_PRIVATE).getString("appearance","System");for(String name:new String[]{"Light","Dark","System"})action(c,(name.equals(mode)?"✓ ":"")+name,()->{getPreferences(MODE_PRIVATE).edit().putString("appearance",name).apply();show();});
  LinearLayout hero=card(body,"My Companion");add(hero,"Pulse is optional. Health tracking works without the mascot.",14,false);
  Switch enabled=new Switch(this);enabled.setText("Show Pulse");enabled.setTextColor(INK);enabled.setChecked(companionEnabled());hero.addView(enabled);enabled.setOnCheckedChangeListener((v,on)->{getPreferences(MODE_PRIVATE).edit().putBoolean("companion",on).apply();show();});
  Switch motion=new Switch(this);motion.setText("Character animations");motion.setTextColor(INK);motion.setChecked(getPreferences(MODE_PRIVATE).getBoolean("companionMotion",true));hero.addView(motion);motion.setOnCheckedChangeListener((v,on)->getPreferences(MODE_PRIVATE).edit().putBoolean("companionMotion",on).apply());
  add(hero,pulseAssets.available()?"Approved artwork installed · Offline":"Install the approved Pulse animation pack to enable the character.",14,false);if(!pulseAssets.bundled())action(hero,pulseAssets.available()?"Replace Pulse animation pack":"Import Pulse animation pack",()->pickPulsePack());action(hero,"Open MyHero wardrobe",()->openWardrobe());
  action(card(body,"Security"),"Open MyPrivacy",()->goTo("Privacy"));
 }
 void homePulse(){if(!companionEnabled())return;LinearLayout c=card(body,"");int hour=LocalTime.now().getHour();String greeting=personal(hour<12?"Good morning":hour<18?"Good afternoon":"Good evening")+"!";LinearLayout r=horizontal();r.setGravity(Gravity.CENTER_VERTICAL);c.addView(r);LinearLayout words=vertical();r.addView(words,new LinearLayout.LayoutParams(0,-2,1));add(words,greeting,21,true);add(words,"Every heartbeat matters.",14,false);
  if(pulseAssets.available()){PulseAssets.Player player=new PulseAssets.Player(this,pulseAssets,skin(),companionMotion(),true);r.addView(player,new LinearLayout.LayoutParams(dp(125),dp(130)));player.play(pendingPulse);pendingPulse="idle";add(words,"Tap Pulse to interact.",12,false);}else{add(words,"Install the approved animation pack in MySettings.",12,false);}
  action(words,"Open wardrobe",()->openWardrobe());
 }

 void openWardrobe(){if(!unlocked){showLocked();return;}previewSkin=skin();goTo("Hero");}
 void heroWardrobe(){
  final int mask=unlockedSkins();int selected=previewSkin>=0&&previewSkin<PulseAssets.SKINS.length?previewSkin:skin();
  LinearLayout heading=card(body,"MyHero · Wardrobe");action(heading,"‹ Back to Home",()->goTo("Home"));
  add(heading,"Choose any skin to see its animated preview. Earned skins can be equipped permanently.",14,false);
  LinearLayout preview=card(body,"");LinearLayout collection=card(body,"Skin collection");
  final Button[] choices=new Button[PulseAssets.SKINS.length];
  final java.util.function.IntConsumer render=k->{
   previewSkin=k;preview.removeAllViews();boolean earned=(unlockedSkins()&(1<<k))!=0;boolean equipped=k==skin();
   add(preview,PulseAssets.SKINS[k],21,true);
   if(pulseAssets.available()){
    PulseAssets.Player player=new PulseAssets.Player(this,pulseAssets,k,companionMotion(),true);
    preview.addView(player,new LinearLayout.LayoutParams(-1,dp(220)));player.play("wave");
    action(preview,"Preview animation",()->player.play("power"));
   }else add(preview,"Pulse artwork is unavailable in this installation. Install the latest bundled APK.",14,false);
   add(preview,equipped?"Currently equipped":earned?"Unlocked · Ready to equip":"Locked · Unlock at "+PulseAssets.MILESTONES[k]+" consecutive monitoring days",14,true);
   if(earned&&!equipped)action(preview,"Equip "+PulseAssets.SKINS[k],()->{getPreferences(MODE_PRIVATE).edit().putInt("skin",k).apply();toast(PulseAssets.SKINS[k]+" equipped");for(int j=0;j<choices.length;j++)if(choices[j]!=null)choices[j].setText(((unlockedSkins()&(1<<j))!=0?"✓ ":"🔒 ")+PulseAssets.SKINS[j]+(j==k?" · Equipped":" · "+(j==0?"Default":PulseAssets.MILESTONES[j]+" days")));goTo("Hero");});
   else if(equipped)add(preview,"✓ This skin is active on Home and at launch.",13,false);
   else add(preview,"You can preview this skin now. Continue your usual monitoring routine to unlock it.",13,false);
   add(preview,"Animated colour preview. Bespoke armour and exclusive powers are planned.",12,false);
   for(int j=0;j<choices.length;j++)if(choices[j]!=null){choices[j].setSelected(j==k);GradientDrawable bgd=bg(j==k?PALE:SURFACE,12);bgd.setStroke(dp(j==k?2:1),j==k?BLUE:PALE);choices[j].setBackground(bgd);}
  };
  for(int j=0;j<PulseAssets.SKINS.length;j++){
   final int k=j;boolean earned=(mask&(1<<j))!=0;String label=(earned?"✓ ":"🔒 ")+PulseAssets.SKINS[j]+(j==skin()?" · Equipped":" · "+(j==0?"Default":PulseAssets.MILESTONES[j]+" days"));
   Button choice=button(label,()->{render.accept(k);toast("Previewing "+PulseAssets.SKINS[k]);scroll.post(()->scroll.smoothScrollTo(0,preview.getTop()));});
   choice.setContentDescription(label+". Tap to preview");choices[j]=choice;LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(6);collection.addView(choice,lp);
  }
  add(collection,"Best recorded streak: "+bestMonitoringStreak()+" days. BP results never affect rewards.",13,false);
  render.accept(selected);
 }
 void home(){LinearLayout c=card(body,"Latest blood pressure");try(Cursor r=q("SELECT * FROM bp ORDER BY at DESC,id DESC LIMIT 1")){if(r.moveToFirst()){c.addView(text(reading(r),38,BLUE,true));int s=r.getInt(2),d=r.getInt(3);add(c,assessment().assess(s,d),19,true);add(c,"Clinical classification: "+category(s,d)+" • "+r.getString(1),14,false);if(!r.isNull(4))add(c,"Pulse "+r.getInt(4)+" bpm",16,false);if(s>180||d>120)add(c,"If chest pain, breathing difficulty, weakness, vision or speech changes occur, seek emergency care. Otherwise repeat after one minute and contact a clinician promptly if still severely high.",14,true);}else add(c,"No readings recorded",15,false);}add(c,assessment().reference(),14,false);action(c,"+ Log reading",()->entry(-1));homePulse();dailyHealthRings();LinearLayout holder=body;if(getResources().getConfiguration().screenWidthDp>=600){LinearLayout row=horizontal();body.addView(row);LinearLayout left=vertical(),right=vertical();LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.rightMargin=dp(6);row.addView(left,lp);row.addView(right,new LinearLayout.LayoutParams(0,-2,1));bpHistory(left);intakeHistory(right);}else{bpHistory(holder);intakeHistory(holder);}}

 class DailyProgress{
  int bpCount,scheduled,taken,skipped;
  float bpFraction(){return bpCount>0?1:0;}
  float medFraction(){return scheduled>0?(float)taken/scheduled:0;}
  float routineFraction(){return (bpFraction()+(scheduled>0?medFraction():0))/(scheduled>0?2:1);}
 }
 DailyProgress dailyProgress(){
  DailyProgress p=new DailyProgress();
  try(Cursor r=q("SELECT COUNT(*) FROM bp WHERE substr(at,1,10)=?",today())){if(r.moveToFirst())p.bpCount=r.getInt(0);}
  try(Cursor r=q("SELECT COUNT(m.id),COALESCE(SUM(CASE WHEN i.status='taken' THEN 1 ELSE 0 END),0),COALESCE(SUM(CASE WHEN i.status='skipped' THEN 1 ELSE 0 END),0) FROM med m LEFT JOIN intake i ON i.med=m.id AND i.day=? AND i.scheduled=m.time",today())){if(r.moveToFirst()){p.scheduled=r.getInt(0);p.taken=r.getInt(1);p.skipped=r.getInt(2);}}
  return p;
 }
 void dailyHealthRings(){
  DailyProgress p=dailyProgress();LinearLayout card=card(body,"Your daily journey");add(card,"Small actions. Meaningful progress.",13,false);
  LinearLayout panel=getResources().getConfiguration().screenWidthDp>=600?horizontal():vertical();panel.setGravity(Gravity.CENTER_VERTICAL);card.addView(panel);
  HealthRings rings=new HealthRings(p);panel.addView(rings,getResources().getConfiguration().screenWidthDp>=600?new LinearLayout.LayoutParams(0,dp(210),1):new LinearLayout.LayoutParams(-1,dp(210)));
  LinearLayout legend=vertical();panel.addView(legend,getResources().getConfiguration().screenWidthDp>=600?new LinearLayout.LayoutParams(0,-2,1):new LinearLayout.LayoutParams(-1,-2));
  ringLegend(legend,BLUE,"Blood pressure",p.bpCount>0?"Recorded today":"Not recorded",()->entry(-1));
  ringLegend(legend,0xff8b79cc,"Medication intake",p.scheduled==0?"No medication scheduled":p.taken+"/"+p.scheduled+" confirmed"+(p.skipped>0?" · "+p.skipped+" skipped":""),()->goTo("Routine"));
  ringLegend(legend,0xff52b6a0,"Daily routine",Math.round(p.routineFraction()*100)+"% of today's monitoring and medication routine",()->goTo("Routine"));
  if(p.routineFraction()>=1)add(card,"✓ Daily journey complete",14,true);
  add(card,"Progress reflects recorded actions, not BP values. Follow your prescribed schedule; extra readings or doses do not increase progress.",12,false);
 }
 void ringLegend(LinearLayout parent,int color,String label,String detail,Runnable action){
  LinearLayout row=horizontal();row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(4),dp(6),dp(4),dp(6));
  View dot=new View(this);dot.setBackground(bg(color,10));row.addView(dot,new LinearLayout.LayoutParams(dp(11),dp(11)));
  LinearLayout info=vertical();info.setPadding(dp(10),0,dp(5),0);add(info,label,14,true);add(info,detail,12,false);row.addView(info,new LinearLayout.LayoutParams(0,-2,1));TextView arrow=text("›",23,BLUE,true);row.addView(arrow);
  row.setMinimumHeight(dp(48));row.setFocusable(true);row.setContentDescription(label+", "+detail);row.setOnClickListener(v->action.run());parent.addView(row,new LinearLayout.LayoutParams(-1,-2));
 }
 class HealthRings extends View{
  final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);final DailyProgress progress;final long started=SystemClock.uptimeMillis();final boolean motion=android.animation.ValueAnimator.areAnimatorsEnabled();
  HealthRings(DailyProgress p){super(MainActivity.this);progress=p;setContentDescription("Daily progress "+Math.round(p.routineFraction()*100)+" percent. Blood pressure "+(p.bpCount>0?"recorded":"not recorded")+". Medication "+p.taken+" of "+p.scheduled+" confirmed.");}
  @Override protected void onDraw(Canvas canvas){super.onDraw(canvas);float unit=Math.min(getWidth()/240f,getHeight()/220f),cx=getWidth()/2f,cy=getHeight()/2f;float t=motion?Math.min(1f,(SystemClock.uptimeMillis()-started)/700f):1f;float ease=1-(1-t)*(1-t)*(1-t);float[] values={progress.bpFraction(),progress.medFraction(),progress.routineFraction()};int[] colors={BLUE,0xff8b79cc,0xff52b6a0};
   paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(13*unit);paint.setStrokeCap(Paint.Cap.ROUND);
   for(int i=0;i<3;i++){float r=(93-i*20)*unit;RectF oval=new RectF(cx-r,cy-r,cx+r,cy+r);paint.setColor(colors[i]);paint.setAlpha(i==1&&progress.scheduled==0?20:38);canvas.drawOval(oval,paint);paint.setAlpha(255);if(values[i]>0)canvas.drawArc(oval,-90,Math.min(359.8f,360*values[i]*ease),false,paint);}
   paint.setStyle(Paint.Style.FILL);paint.setColor(INK);paint.setTextAlign(Paint.Align.CENTER);paint.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));paint.setTextSize(27*unit);canvas.drawText(Math.round(progress.routineFraction()*100*ease)+"%",cx,cy+5*unit,paint);
   paint.setTypeface(Typeface.DEFAULT);paint.setTextSize(10*unit);canvas.drawText("Daily progress",cx,cy+21*unit,paint);if(t<1&&isShown())postInvalidateOnAnimation();
  }
 }
 void bpHistory(LinearLayout parent){LinearLayout c=card(parent,"Reading history");int count=0;try(Cursor r=q("SELECT * FROM bp ORDER BY at DESC,id DESC")){count=r.getCount();while(r.moveToNext()&&(allBP||r.getPosition()<3)){long id=r.getLong(0);add(c,reading(r),18,true);add(c,assessment().assess(r.getInt(2),r.getInt(3))+" • "+category(r.getInt(2),r.getInt(3)),13,true);add(c,r.getString(1),12,false);action(c,"Edit / delete",()->entry(id));}}if(count==0)add(c,"No readings yet.",14,false);if(count>3)action(c,allBP?"Back":"See more · "+count+" readings",()->{allBP=!allBP;show();});}
 void intakeHistory(LinearLayout parent){LinearLayout c=card(parent,"Medication intake history");int count=0;try(Cursor r=q("SELECT name,dose,at,qty FROM intake WHERE status='taken' ORDER BY at DESC,id DESC")){count=r.getCount();while(r.moveToNext()&&(allMeds||r.getPosition()<3)){add(c,r.getString(0)+" · "+r.getString(1),16,true);add(c,r.getString(2)+" · "+r.getDouble(3)+" tablet(s) · Taken",13,false);}}if(count==0)add(c,"No confirmed intakes yet.",14,false);if(count>3)action(c,allMeds?"Back":"See more · "+count+" intakes",()->{allMeds=!allMeds;show();});}
 EditText field(LinearLayout l,String label,String value,int type){add(l,label,14,false);EditText e=new EditText(new ContextThemeWrapper(this,dark?android.R.style.Theme_Material:android.R.style.Theme_Material_Light));e.setText(value);e.setTextColor(INK);e.setTextSize(16);e.setInputType(type);e.setSingleLine(true);l.addView(e);return e;}
 LinearLayout form(){LinearLayout l=vertical();l.setPadding(dp(20),dp(10),dp(20),dp(8));return l;}
 String val(EditText e){return e.getText().toString().trim();}void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}

 void showReadingFeedback(int sys,int dia){
  if(!unlocked||isFinishing()||isDestroyed())return;
  boolean severe=sys>180||dia>120;
  LinearLayout content=form();content.setGravity(Gravity.CENTER_HORIZONTAL);
  TextView value=text(sys+"/"+dia+" mmHg",34,BLUE,true);value.setGravity(Gravity.CENTER);content.addView(value);
  add(content,assessment().assess(sys,dia),19,true);add(content,assessment().reference(),13,false);TextView status=text("Clinical classification: "+category(sys,dia),16,severe?ORANGE:INK,true);status.setGravity(Gravity.CENTER);content.addView(status);
  if(severe){
   add(content,"If you have chest pain, shortness of breath, weakness, numbness, vision changes or difficulty speaking, seek emergency care now. Otherwise repeat after at least one minute and contact a clinician promptly if still severely high.",15,true);
  }else{
   if(companionEnabled()&&pulseAssets.available()){
    PulseAssets.Player player=new PulseAssets.Player(this,pulseAssets,skin(),companionMotion(),false);
    content.addView(player,new LinearLayout.LayoutParams(-1,dp(190)));
    player.setContentDescription("Pulse acknowledges that your reading has been recorded.");
    player.post(()->player.play("thumb"));
   }
   add(content,personal("Well done")+"! Your reading has been recorded. Every check helps you know your numbers.",15,false);
   if(sys>=130||dia>=80)add(content,"Your reading is above the normal range. Continue your monitoring plan and discuss persistent high readings with your clinician.",14,false);
   else if(sys<90||dia<60)add(content,"A component of this reading is low. If you feel dizzy or unwell, seek medical advice.",14,false);
  }
  ScrollView panel=new ScrollView(this);panel.addView(content);
  AlertDialog confirmation=new TrackedBuilder().setTitle("Reading recorded").setView(panel).setPositiveButton("Done",null).create();
  confirmation.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);confirmation.show();
 }
 void entry(long id){LinearLayout l=form();String a="",b="",p="",note="",date=now();if(id>=0)try(Cursor r=q("SELECT * FROM bp WHERE id=?",Long.toString(id))){if(r.moveToFirst()){date=r.getString(1);a=r.getString(2);b=r.getString(3);p=r.isNull(4)?"":r.getString(4);note=r.getString(5);}}EditText s=field(l,"Systolic (mmHg)",a,2),d=field(l,"Diastolic (mmHg)",b,2),pulse=field(l,"Pulse (optional)",p,2),when=field(l,"Date/time · yyyy-MM-dd HH:mm:ss",date,1),notes=field(l,"Notes",note,1);ScrollView sv=new ScrollView(this);sv.addView(l);AlertDialog dialog=new TrackedBuilder().setTitle(id<0?"Log blood pressure":"Edit reading").setView(sv).setNegativeButton("Cancel",null).setPositiveButton("Save",null).create();if(id>=0)dialog.setButton(AlertDialog.BUTTON_NEUTRAL,"Delete",(x,y)->new TrackedBuilder().setMessage("Delete this reading?").setNegativeButton("Cancel",null).setPositiveButton("Delete",(z,w)->{db.delete("bp","id=?",new String[]{""+id});show();}).show());dialog.show();dialog.getButton(-1).setOnClickListener(v->{try{int sys=Integer.parseInt(val(s)),dia=Integer.parseInt(val(d));Integer pr=val(pulse).isEmpty()?null:Integer.valueOf(val(pulse));LocalDateTime dt=LocalDateTime.parse(val(when),DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));if(sys<=dia||dia<=0||sys>32767||(pr!=null&&(pr<=0||pr>32767))||dt.isAfter(LocalDateTime.now()))throw new Exception();ContentValues cv=new ContentValues();cv.put("at",val(when));cv.put("sys",sys);cv.put("dia",dia);cv.put("pulse",pr);cv.put("notes",val(notes));if(id<0)db.insertOrThrow("bp",null,cv);else db.update("bp",cv,"id=?",new String[]{""+id});dialog.dismiss();if(id<0){pendingPulse="idle";tab="Home";}show();if(id<0)showReadingFeedback(sys,dia);}catch(Exception e){toast("Check values and date/time. Systolic must exceed diastolic.");}});}
 void meds(){LinearLayout c=card(body,"MyMeds");action(c,"+ Add medication",()->medForm());try(Cursor r=q("SELECT * FROM med ORDER BY id")){while(r.moveToNext()){long id=r.getLong(0);String name=r.getString(1);LinearLayout m=card(body,name+" · "+r.getString(2));double stock=r.getDouble(4),cap=r.getDouble(5),pct=cap>0?stock/cap*100:0;add(m,"Scheduled "+r.getString(6)+" daily",15,false);add(m,"Remaining: "+stock+" tablets",18,true);if(pct<=25)m.addView(text(pct<=10?"Critical stock — check refill":"Low stock — check refill",14,ORANGE,true));action(m,"Refill / correct stock",()->refill(id));}}}
 void medForm(){LinearLayout l=form();EditText name=field(l,"Medication name","",1),dose=field(l,"Prescribed dosage","",1),qty=field(l,"Tablets per dose","1",8194),stock=field(l,"Tablets in stock","",8194);final int[] hour={8},minute={0};Button t=button("08:00 · Select daily time",()->{});t.setOnClickListener(v->{TimePickerDialog picker=new TimePickerDialog(this,dark?android.R.style.Theme_Material_Dialog_Alert:android.R.style.Theme_Material_Light_Dialog_Alert,(view,h,m)->{hour[0]=h;minute[0]=m;t.setText(String.format(Locale.US,"%02d:%02d",h,m));},hour[0],minute[0],true);track(picker);picker.show();});l.addView(t);AlertDialog d=new TrackedBuilder().setTitle("Add prescribed medication").setView(l).setNegativeButton("Cancel",null).setPositiveButton("Save",null).create();d.show();d.getButton(-1).setOnClickListener(v->{try{double q=Double.parseDouble(val(qty)),s=Double.parseDouble(val(stock));if(val(name).isEmpty()||val(dose).isEmpty()||!Double.isFinite(q)||!Double.isFinite(s)||q<=0||s<0)throw new Exception();ContentValues cv=new ContentValues();cv.put("name",val(name));cv.put("dose",val(dose));cv.put("qty",q);cv.put("stock",s);cv.put("capacity",s);cv.put("time",String.format(Locale.US,"%02d:%02d",hour[0],minute[0]));db.insertOrThrow("med",null,cv);syncReminders();d.dismiss();show();}catch(Exception e){toast("Enter medication, dosage and valid quantities.");}});}
 void refill(long id){LinearLayout l=form();EditText e=field(l,"Actual tablets currently in stock","",8194);AlertDialog d=new TrackedBuilder().setTitle("Update physical stock count").setView(l).setNegativeButton("Cancel",null).setPositiveButton("Save",null).create();d.show();d.getButton(-1).setOnClickListener(v->{try{double n=Double.parseDouble(val(e));if(!Double.isFinite(n)||n<0)throw new Exception();ContentValues cv=new ContentValues();cv.put("stock",n);cv.put("capacity",n);db.update("med",cv,"id=?",new String[]{""+id});d.dismiss();show();}catch(Exception x){toast("Enter a valid count.");}});}
 void routine(){LinearLayout c=card(body,"Log Medication Intake");if(companionEnabled()&&pulseAssets.available()&&!pendingPulse.equals("idle")&&!pendingPulse.equals("wave")){PulseAssets.Player feedback=new PulseAssets.Player(this,pulseAssets,skin(),companionMotion(),false);c.addView(feedback,new LinearLayout.LayoutParams(-1,dp(120)));feedback.play(pendingPulse);pendingPulse="idle";}add(c,today()+" · Confirm only doses already taken.",14,false);try(Cursor r=q("SELECT * FROM med ORDER BY time")){if(r.getCount()==0)add(c,"Add a medication in MyMeds first.",14,false);while(r.moveToNext()){long id=r.getLong(0);String name=r.getString(1),dose=r.getString(2),time=r.getString(6);double qty=r.getDouble(3);String status="pending";try(Cursor a=q("SELECT status FROM intake WHERE med=? AND day=? AND scheduled=?",""+id,today(),time)){if(a.moveToFirst())status=a.getString(0);}LinearLayout m=card(body,name+" · "+dose);add(m,time+" · "+status,16,false);if(status.equals("pending")){action(m,"Taken",()->new TrackedBuilder().setMessage("Confirm you already took this scheduled dose?").setNegativeButton("Cancel",null).setPositiveButton("Confirm",(x,y)->log(id,name,dose,time,qty,"taken")).show());action(m,"Skipped",()->log(id,name,dose,time,qty,"skipped"));}else add(m,"Recorded for today.",13,false);}}reminderControls();}
 void log(long id,String name,String dose,String time,double qty,String status){boolean wasComplete=dailyProgress().routineFraction()>=1f;boolean confirmed=false;db.beginTransaction();try{ContentValues cv=new ContentValues();cv.put("med",id);cv.put("name",name);cv.put("dose",dose);cv.put("qty",status.equals("taken")?qty:0);cv.put("day",today());cv.put("scheduled",time);cv.put("at",now());cv.put("status",status);long n=db.insertWithOnConflict("intake",null,cv,SQLiteDatabase.CONFLICT_IGNORE);if(n!=-1&&status.equals("taken")){db.execSQL("UPDATE med SET stock=MAX(0,stock-?) WHERE id=?",new Object[]{qty,id});confirmed=true;}db.setTransactionSuccessful();}finally{db.endTransaction();}if(confirmed){pendingPulse=!wasComplete&&dailyProgress().routineFraction()>=1f?"victory":"dance";toast(personal("Great job")+"! Your intake has been recorded.");}show();}
 String start(){return LocalDate.now().minusDays(period-1).toString();}
 void periodButtons(LinearLayout c){LinearLayout r=horizontal();for(int n:new int[]{7,14,30,90})r.addView(button(""+n+"d",()->{period=n;show();}),new LinearLayout.LayoutParams(0,-2,1));c.addView(r);}
 void insights(){LinearLayout c=card(body,"MyInsights");periodButtons(c);c.addView(new Trend(),new LinearLayout.LayoutParams(-1,dp(240)));add(c,"Blue: systolic · Purple: diastolic. Missing days remain gaps.",12,false);add(c,"Dashed lines: "+assessment().reference(),13,false);try(Cursor r=q("SELECT COUNT(*),AVG(sys),AVG(dia),AVG(pulse) FROM bp WHERE substr(at,1,10)>=? AND substr(at,1,10)<=?",start(),today())){if(r.moveToFirst()&&r.getInt(0)>0)add(c,String.format(Locale.US,"Average %.1f / %.1f mmHg · %d readings",r.getDouble(1),r.getDouble(2),r.getInt(0)),18,true);else add(c,"No readings in selected period.",14,false);}}
 class Trend extends View {Paint p=new Paint(3);Trend(){super(MainActivity.this);}protected void onDraw(Canvas c){super.onDraw(c);float left=dp(4),right=getWidth()-dp(29),top=dp(12),bottom=getHeight()-dp(26);double[] s=new double[period],d=new double[period];int max=160,min=40;try(Cursor r=q("SELECT substr(at,1,10),AVG(sys),AVG(dia) FROM bp WHERE substr(at,1,10)>=? AND substr(at,1,10)<=? GROUP BY substr(at,1,10)",start(),today())){while(r.moveToNext()){int i=(int)java.time.temporal.ChronoUnit.DAYS.between(LocalDate.parse(start()),LocalDate.parse(r.getString(0)));if(i>=0&&i<period){s[i]=r.getDouble(1);d[i]=r.getDouble(2);max=Math.max(max,(int)Math.ceil(s[i]));min=Math.min(min,(int)Math.floor(d[i]));}}}max=Math.max(max,assessment().sys);min=Math.min(min,assessment().dia);p.setTextSize(dp(9));for(int k=0;k<5;k++){float y=bottom-(bottom-top)*k/4;p.setColor(PALE);c.drawLine(left,y,right,y,p);p.setColor(INK);c.drawText(""+(min+(max-min)*k/4),right+dp(2),y+dp(3),p);}{p.setPathEffect(new DashPathEffect(new float[]{dp(5),dp(4)},0));p.setStrokeWidth(dp(1));for(int v:new int[]{assessment().sys,assessment().dia}){float yy=bottom-(float)(v-min)/(max-min)*(bottom-top);p.setColor(v==assessment().sys?BLUE:0xff8b79cc);c.drawLine(left,yy,right,yy,p);}p.setPathEffect(null);}for(int series=0;series<2;series++){double[] a=series==0?s:d;p.setColor(series==0?BLUE:0xff8b79cc);p.setStrokeWidth(dp(2));float px=0,py=0;boolean prev=false;for(int i=0;i<period;i++){float x=left+(right-left)*i/Math.max(1,period-1);if(a[i]<=0){prev=false;continue;}float y=bottom-(float)((a[i]-min)/(max-min))*(bottom-top);if(prev)c.drawLine(px,py,x,y,p);c.drawCircle(x,y,dp(2),p);px=x;py=y;prev=true;}}p.setColor(INK);p.setTextSize(dp(period<=30?7:9));for(int i=0;i<period;i++){if(period>30&&i%7!=0&&i!=period-1)continue;String day=""+LocalDate.parse(start()).plusDays(i).getDayOfMonth();float x=left+(right-left)*i/Math.max(1,period-1);c.drawText(day,x,bottom+dp(13),p);}}}

 String selectedStreakDay="";
 class DayRecord {
  String day; int count,medCount; double sys,dia; boolean severe,low;
  DayRecord(String d){day=d;}
  int kind(){if(count==0)return 6;if(severe||sys>180||dia>120)return 4;if(sys>=140||dia>=90)return 3;if(sys>=130||dia>=80)return 2;if(low||sys<90||dia<60)return 5;if(sys>=120)return 1;return 0;}
  String label(){return new String[]{"Normal daily average","Elevated daily average","Hypertensive Stage 1 daily average","Hypertensive Stage 2 daily average","Severely high reading recorded","Low BP component recorded","No BP reading"}[kind()];}
  String value(){return count==0?"—":String.format(Locale.US,"%.0f/%.0f",sys,dia);}
  int tint(){if(dark)return new int[]{0xff233c34,0xff49412b,0xff493525,0xff472e36,0xff4c2931,0xff263e57,0xff2a3549}[kind()];return new int[]{0xffe7f4ec,0xfffff5d9,0xffffefdf,0xfffce7e7,0xfffce4e4,0xffe3edfc,0xfff0f3f8}[kind()];}
 }
 class LiveFace extends View {
  final int kind; final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG); long start=0;
  LiveFace(int k){super(MainActivity.this);kind=k;setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);}
  void replay(){if(kind!=6&&android.animation.ValueAnimator.areAnimatorsEnabled()){start=SystemClock.uptimeMillis();invalidate();}}
  void fill(Canvas c,int color,float x,float y,float r){p.setStyle(Paint.Style.FILL);p.setColor(color);c.drawCircle(x,y,r,p);}
  void stroke(int color,float width){p.setColor(color);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(width);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);}
  void eye(Canvas c,float x,float y,float blink){p.setStyle(Paint.Style.FILL);p.setColor(0xff62472c);c.drawOval(x-3.5f,y-5*blink,x+3.5f,y+5*blink,p);}
  @Override protected void onDraw(Canvas c){super.onDraw(c);float scale=Math.min(getWidth(),getHeight())/86f;long elapsed=start==0?9999:SystemClock.uptimeMillis()-start;boolean anim=elapsed<1800&&isShown();float t=anim?elapsed/1800f:0f,w=(float)Math.sin(Math.PI*t),wave=(float)Math.sin(2*Math.PI*t);c.save();c.translate(getWidth()/2f,getHeight()/2f);c.scale(scale,scale);
   if(anim){switch(kind){case 0:c.translate(0,-8*w);c.rotate(-6*wave);break;case 1:c.scale(1+.07f*w,1+.07f*w);break;case 2:c.rotate(-9*wave);break;case 3:c.translate(2*wave,0);break;case 4:c.scale(1+.06f*w,1+.06f*w);break;case 5:c.translate(0,-6*w);break;}}
   c.translate(-43,-43);float blink=anim&&t>.43f&&t<.52f?.15f:1;
   if(kind==6){fill(c,0xffd7e0ec,43,43,17);stroke(0xff9caec5,3);c.drawLine(36,43,50,43,p);}
   else if(kind==4){fill(c,0xfffce4e4,43,43,38);p.setColor(0xffd95660);p.setStyle(Paint.Style.FILL);Path triangle=new Path();triangle.moveTo(43,10);triangle.lineTo(77,70);triangle.lineTo(9,70);triangle.close();c.drawPath(triangle,p);stroke(Color.WHITE,6);c.drawLine(43,31,43,49,p);fill(c,Color.WHITE,43,59,3);}
   else if(kind==5){p.setStyle(Paint.Style.FILL);p.setColor(0xffa4c6f7);Path drop=new Path();drop.moveTo(43,5);drop.cubicTo(34,23,13,40,13,55);drop.cubicTo(13,94,73,94,73,55);drop.cubicTo(73,40,52,23,43,5);drop.close();c.drawPath(drop,p);eye(c,32,51,blink);eye(c,54,51,blink);stroke(0xff26354d,2.5f);Path m=new Path();m.moveTo(36,63);m.quadTo(43,67,50,63);c.drawPath(m,p);}
   else {fill(c,new int[]{0xfff7d269,0xfff8db8e,0xfff7c17f,0xfff4b17f}[kind],43,43,37);p.setColor(0x44ffffff);p.setStyle(Paint.Style.FILL);c.save();c.rotate(-30,25,20);c.drawOval(12,13,38,27,p);c.restore();eye(c,30,36,blink);eye(c,56,36,blink);stroke(0xff62472c,3.5f);Path m=new Path();if(kind==0){m.moveTo(30,49);m.quadTo(43,66,56,49);}else if(kind==1){m.moveTo(33,51);m.quadTo(43,58,53,51);}else if(kind==2){m.moveTo(34,53);m.lineTo(52,53);}else{m.moveTo(33,57);m.quadTo(43,47,53,57);}c.drawPath(m,p);if(kind==0){fill(c,0x77e9a36b,20,47,6);fill(c,0x77e9a36b,66,47,6);}}
   c.restore();if(anim)postInvalidateOnAnimation();
  }
 }
 void streak(){
  LinearLayout summary=card(body,"MyStreak");Set<String> days=new HashSet<>();Map<String,DayRecord> records=new LinkedHashMap<>();
  for(int i=29;i>=0;i--){String key=LocalDate.now().minusDays(i).toString();records.put(key,new DayRecord(key));}
  try(Cursor r=q("SELECT substr(at,1,10),COUNT(*),AVG(sys),AVG(dia),MAX(CASE WHEN sys>180 OR dia>120 THEN 1 ELSE 0 END),MAX(CASE WHEN sys<90 OR dia<60 THEN 1 ELSE 0 END) FROM bp GROUP BY substr(at,1,10)")){while(r.moveToNext()){String key=r.getString(0);days.add(key);DayRecord d=records.get(key);if(d!=null){d.count=r.getInt(1);d.sys=r.getDouble(2);d.dia=r.getDouble(3);d.severe=r.getInt(4)>0;d.low=r.getInt(5)>0;}}}
  try(Cursor r=q("SELECT day,COUNT(*) FROM intake WHERE status='taken' AND day>=? AND day<=? GROUP BY day",LocalDate.now().minusDays(29).toString(),today())){while(r.moveToNext()){DayRecord d=records.get(r.getString(0));if(d!=null)d.medCount=r.getInt(1);}}
  LocalDate date=LocalDate.now();if(!days.contains(date.toString()))date=date.minusDays(1);int n=0;while(days.contains(date.toString())){n++;date=date.minusDays(1);}
  add(summary,n+" day monitoring streak 🔥",25,true);int recorded=0;for(DayRecord d:records.values())if(d.count>0)recorded++;add(summary,recorded+"/30 days recorded · Every reading counts.",14,false);
  ProgressBar progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);progress.setMax(30);progress.setProgress(recorded);progress.setProgressTintList(android.content.res.ColorStateList.valueOf(BLUE));summary.addView(progress,new LinearLayout.LayoutParams(-1,dp(12)));
  LinearLayout calendar=card(body,"Daily Health Timeline");add(calendar,"Last 30 days · Tap a date to animate its emoji.",13,false);
  if(!records.containsKey(selectedStreakDay))selectedStreakDay=today();
  LinearLayout details=vertical();List<LinearLayout> tiles=new ArrayList<>();List<LiveFace> faces=new ArrayList<>();List<DayRecord> list=new ArrayList<>(records.values());
  for(int i=0;i<6;i++){LinearLayout row=horizontal();for(int j=0;j<5;j++){DayRecord d=list.get(i*5+j);LinearLayout tile=vertical();tile.setGravity(Gravity.CENTER);tile.setPadding(dp(1),dp(5),dp(1),dp(5));GradientDrawable tint=bg(d.tint(),10);if(d.day.equals(selectedStreakDay))tint.setStroke(dp(2),BLUE);tile.setBackground(tint);
   TextView dt=text(LocalDate.parse(d.day).format(DateTimeFormatter.ofPattern("d MMM",Locale.getDefault())),10,INK,false);dt.setGravity(Gravity.CENTER);tile.addView(dt);
   LiveFace face=new LiveFace(d.kind());tile.addView(face,new LinearLayout.LayoutParams(dp(33),dp(33)));TextView value=text(d.value(),11,INK,true);value.setGravity(Gravity.CENTER);tile.addView(value);
   TextView icons=text((d.count>0?"♥":"")+(d.medCount>0?" 💊":"")+(d.count==0&&d.medCount==0?"—":""),10,BLUE,false);icons.setGravity(Gravity.CENTER);tile.addView(icons);
   tile.setContentDescription(d.day+", "+d.label()+", "+d.value()+", "+d.medCount+" confirmed medication intakes");tile.setFocusable(true);tile.setClickable(true);tiles.add(tile);faces.add(face);
   tile.setOnClickListener(v->{selectedStreakDay=d.day;for(int k=0;k<tiles.size();k++){GradientDrawable g=bg(list.get(k).tint(),10);boolean sel=list.get(k).day.equals(d.day);if(sel)g.setStroke(dp(2),BLUE);tiles.get(k).setBackground(g);tiles.get(k).setSelected(sel);}face.replay();showStreakDetail(details,d,true);});
   LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.setMargins(dp(2),dp(2),dp(2),dp(2));row.addView(tile,lp);
  }calendar.addView(row);}
  calendar.addView(details);showStreakDetail(details,records.get(selectedStreakDay),true);
  add(calendar,"Emojis describe recorded BP, not personal success. All recorded days earn equal streak credit.",12,false);
 }
 void showStreakDetail(LinearLayout detail,DayRecord d,boolean animate){detail.removeAllViews();detail.setPadding(dp(8),dp(12),dp(8),dp(6));LinearLayout row=horizontal();row.setGravity(Gravity.CENTER_VERTICAL);LiveFace face=new LiveFace(d.kind());row.addView(face,new LinearLayout.LayoutParams(dp(70),dp(70)));LinearLayout info=vertical();info.setPadding(dp(10),0,0,0);add(info,LocalDate.parse(d.day).format(DateTimeFormatter.ofPattern("d MMMM yyyy",Locale.getDefault())),15,true);add(info,d.count>0?d.value()+" mmHg · daily average":"No BP reading recorded",18,true);if(d.count>0)add(info,d.severe?"Severely high reading recorded":d.low?"Low BP component recorded":assessment().assess(d.sys,d.dia)+" (daily average)",14,true);add(info,d.label(),13,false);add(info,d.count+" BP reading(s) · "+d.medCount+" medication intake(s)",12,false);if(d.count>0)add(info,"✓ Monitoring recorded",13,true);row.addView(info,new LinearLayout.LayoutParams(0,-2,1));detail.addView(row);if(animate)face.replay();if(d.severe)add(detail,"A severely high reading was recorded on this date. Review individual readings; if this is current and accompanied by chest pain, breathing difficulty, weakness, vision or speech changes, seek emergency care.",13,true);}
 String csv(String s){if(s==null)s="";if(s.matches("^[\\s]*[=+\\-@].*"))s="'"+s;return "\""+s.replace("\"","\"\"")+"\"";}
 void reports(){LinearLayout c=card(body,"MyReports · Clinical Professional");periodButtons(c);add(c,start()+" to "+today(),15,true);add(c,"Clinical report • Local health records",13,false);add(c,assessment().reference(),14,true);try(Cursor r=q("SELECT COUNT(*) FROM bp WHERE substr(at,1,10)>=? AND substr(at,1,10)<=?",start(),today())){if(r.moveToFirst())add(c,r.getInt(0)+" blood pressure readings in this period",14,false);}LinearLayout pdf=card(body,"PDF · Clinical Health Report");add(pdf,"Print-ready A4 report with summary, trend chart and paginated reading and medication histories.",14,false);action(pdf,"Share clinical PDF",()->reviewReport("pdf"));LinearLayout excel=card(body,"Excel · Clinical Workbook");add(excel,"Three styled worksheets: Clinical Summary, BP Readings and Medication History.",14,false);action(excel,"Share Excel workbook",()->reviewReport("xlsx"));LinearLayout csv=card(body,"CSV · Universal Health Data");add(csv,"Structured raw records with units, dates, classification and notes.",14,false);action(csv,"Share CSV data",()->reviewReport("csv"));add(card(body,"Privacy"),"Files contain private self-reported health data. Exports are not password-protected. Review before sharing. No cloud upload.",14,false);}
 void reviewReport(String format){new TrackedBuilder().setTitle("Review before sharing").setMessage("Period: "+start()+" to "+today()+"\nFormat: "+format.toUpperCase(Locale.US)+"\nIncludes blood pressure readings, notes and medication intake history. The exported file is not encrypted. Share only with your intended recipient.").setNegativeButton("Cancel",null).setPositiveButton("Authenticate & share",(d,w)->authorizeExport(format)).show();}
 void export(String format){if(!unlocked||!Arrays.asList("pdf","xlsx","csv").contains(format))return;File f=null;try{File dir=new File(getCacheDir(),"reports");if(!dir.exists()&&!dir.mkdirs())throw new IOException("Cannot create reports directory");File[] old=dir.listFiles();if(old!=null)for(File item:old)if(item.isFile()&&item.getName().startsWith("My120-")&&System.currentTimeMillis()-item.lastModified()>86400000L)item.delete();String from=start(),to=today();String name="My120-Clinical-"+from+"-to-"+to+"-"+System.currentTimeMillis()+"."+format;f=new File(dir,name);ClinicalReports report=new ClinicalReports(from,to,assessment());try(Cursor r=q("SELECT * FROM bp WHERE substr(at,1,10)>=? AND substr(at,1,10)<=? ORDER BY at,id",from,to)){report.readBP(r);}try(Cursor r=q("SELECT day,scheduled,at,name,dose,qty,status FROM intake WHERE day>=? AND day<=? ORDER BY day,scheduled,at",from,to)){report.readMed(r);}if(format.equals("pdf"))report.pdf(f);else if(format.equals("xlsx"))report.xlsx(f);else report.csv(f);Uri uri=Uri.parse("content://com.my120.nativeapp.reports/"+name);Intent share=new Intent(Intent.ACTION_SEND);share.setType(format.equals("pdf")?"application/pdf":format.equals("xlsx")?"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet":"text/csv");share.putExtra(Intent.EXTRA_STREAM,uri);share.setClipData(ClipData.newRawUri("My120 clinical report",uri));share.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);startActivity(Intent.createChooser(share,"Share My120 Hub report"));}catch(Exception e){if(f!=null)f.delete();toast("Unable to generate or share report.");}}
}
