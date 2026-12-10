package com.my120.nativeapp;
import android.app.*;import android.os.*;import android.content.*;import android.content.res.Configuration;import android.database.Cursor;import android.database.sqlite.*;import android.graphics.*;import android.graphics.drawable.GradientDrawable;import android.net.Uri;import android.view.*;import android.widget.*;import java.util.*;import java.time.*;import java.time.format.*;import java.io.*;import android.graphics.pdf.PdfDocument;

public class MainActivity extends Activity {
 int BLUE=0xff4276d9,INK=0xff26354d,BG=0xfff5f8ff,PALE=0xffdce8fc,SURFACE=Color.WHITE,GREEN=0xff27855f,ORANGE=0xffa75b25,MUTED=0xff536782; boolean dark=false; PulseAssets pulseAssets; String pendingPulse="wave"; int previewSkin=-1;
 SQLiteDatabase db; LinearLayout root,body,nav; ScrollView scroll; String tab="Home"; int period=30; boolean allBP=false,allMeds=false; private boolean splashActive=false; private boolean unlocked=false,authBusy=false; private long stoppedAt=-1; private Runnable credentialAction; private android.os.CancellationSignal authCancel; private final Set<Dialog> openDialogs=new HashSet<>(); private final Handler splashHandler=new Handler(Looper.getMainLooper()); final String[] tabs={"Home","Meds","Routine","Insights","Streak","Reports"};
 int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
 String today(){return LocalDate.now().toString();} String now(){return LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));}
 @Override public void onCreate(Bundle b){super.onCreate(b);pulseAssets=new PulseAssets(this);applyAppearance();getWindow().setFlags(WindowManager.LayoutParams.FLAG_SECURE,WindowManager.LayoutParams.FLAG_SECURE);db=new SQLiteOpenHelper(this,"my120-local.db",null,1){public void onCreate(SQLiteDatabase d){CloudBackup.createSchema(d);}public void onUpgrade(SQLiteDatabase d,int o,int n){}}.getWritableDatabase();if(b!=null){tab=b.getString("tab","Home");show();}else{acceptReminderIntent(getIntent());launchSplash();}}

 boolean pendingWidgetLog=false;
 void acceptReminderIntent(Intent i){if(i==null)return;if("com.my120.OPEN_BP".equals(i.getAction())){pendingWidgetLog=true;i.setAction(Intent.ACTION_MAIN);}String destination=i.getStringExtra("reminderTab");if("BP".equals(destination))tab="Home";else if("Routine".equals(destination))tab="Routine";i.removeExtra("reminderTab");}
 @Override protected void onNewIntent(Intent i){super.onNewIntent(i);setIntent(i);acceptReminderIntent(i);lockNow();}
 @Override public void onSaveInstanceState(Bundle b){b.putString("tab",tab);super.onSaveInstanceState(b);}
 @Override public void onConfigurationChanged(Configuration c){super.onConfigurationChanged(c);applyAppearance();if(!splashActive&&!unlockTransition)show();}
 @Override protected void onDestroy(){splashHandler.removeCallbacksAndMessages(null);if(authCancel!=null)authCancel.cancel();credentialAction=null;closeDialogs();super.onDestroy();}


 class TrackedBuilder extends AlertDialog.Builder{
  TrackedBuilder(){super(MainActivity.this,dark?android.R.style.Theme_Material_Dialog_Alert:android.R.style.Theme_Material_Light_Dialog_Alert);}
  @Override public AlertDialog create(){AlertDialog d=super.create();track(d);return d;}
 }
 void track(Dialog d){openDialogs.add(d);d.setOnDismissListener(x->openDialogs.remove(d));}
 void closeDialogs(){for(Dialog d:new ArrayList<>(openDialogs))d.dismiss();openDialogs.clear();}
 long lockDelay(){return getPreferences(MODE_PRIVATE).getLong("lockDelay",0);}
 @Override protected void onStop(){super.onStop();foreground=false;if(!authBusy)autoUnlockAttempted=false;stoppedAt=SystemClock.elapsedRealtime();if(!authBusy&&lockDelay()==0)lockNow();}
 @Override protected void onResume(){super.onResume();foreground=true;if(!authBusy&&stoppedAt>=0&&SystemClock.elapsedRealtime()-stoppedAt>=lockDelay())lockNow();stoppedAt=-1;if(unlocked){syncReminders();if(!setupComplete()&&!splashActive&&!unlockTransition)showOnboarding();}else maybeAutoUnlock();}
 void lockNow(){cloudSession=null;cloudEpoch++;unlocked=false;unlockTransition=false;closeDialogs();if(onboardingWelcome){onboardingWelcome=false;splashActive=false;splashHandler.removeCallbacksAndMessages(null);}if(!splashActive&&!isFinishing()&&!isDestroyed())showLocked();}
 boolean deviceSecure(){KeyguardManager km=getSystemService(KeyguardManager.class);return km!=null&&km.isDeviceSecure();}

 private boolean autoUnlockAttempted=false,unlockTransition=false;
 private boolean foreground=false;
 void requestUnlock(){if(!unlocked&&!authBusy&&deviceSecure()&&foreground&&!splashActive){autoUnlockAttempted=true;authenticate("Unlock My120 Hub",()->{unlocked=true;syncReminders();playUnlockTransition();});}}
 void maybeAutoUnlock(){if(!autoUnlockAttempted&&!unlocked&&!authBusy&&foreground&&!splashActive&&deviceSecure()){autoUnlockAttempted=true;getWindow().getDecorView().post(()->{if(foreground&&!unlocked&&!authBusy&&!splashActive)requestUnlock();});}}
 void showLocked(){applyAppearance();
  LinearLayout page=vertical();page.setGravity(Gravity.CENTER);page.setPadding(dp(28),dp(24),dp(28),dp(24));page.setBackgroundColor(BG);setContentView(page);
  TextView mark=text("♡",72,BLUE,true);mark.setGravity(Gravity.CENTER);page.addView(mark);
  TextView title=text("My120 Hub",34,BLUE,true);title.setGravity(Gravity.CENTER);page.addView(title);
  TextView tag=text("Know your numbers.",15,MUTED,false);tag.setGravity(Gravity.CENTER);page.addView(tag);
  TextView locked=text("Locked",19,INK,true);locked.setGravity(Gravity.CENTER);page.addView(locked);
  Button unlock=button("Unlock",()->requestUnlock());unlock.setBackground(bg(BLUE,16));unlock.setTextColor(dark?0xff101b30:Color.WHITE);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(210),dp(52));lp.topMargin=dp(22);lp.gravity=Gravity.CENTER;page.addView(unlock,lp);
  if(!deviceSecure()){TextView msg=text("Set a secure device lock first.",14,INK,false);msg.setGravity(Gravity.CENTER);page.addView(msg);Button settings=button("Device security",()->startActivity(new Intent(android.provider.Settings.ACTION_SECURITY_SETTINGS)));page.addView(settings,new LinearLayout.LayoutParams(dp(210),dp(48)));}
  maybeAutoUnlock();
 }

 private static final long RIPPLE_MS=650L;
 void playUnlockTransition(){
  if(!unlocked||!foreground){lockNow();return;}
  if(!android.animation.ValueAnimator.areAnimatorsEnabled()){show();return;}
  // Complete onboarding and its welcome independently of the dashboard reveal.
  if(!setupComplete()||getPreferences(MODE_PRIVATE).getBoolean("welcomePending",false)){
   unlockTransition=true;EnergyRipple overlay=new EnergyRipple();setContentView(overlay);overlay.postDelayed(()->{if(!unlockTransition||!overlay.isAttachedToWindow())return;unlockTransition=false;if(unlocked&&foreground)show();else lockNow();},RIPPLE_MS);return;
  }
  show();if(root==null||!unlocked||!foreground)return;
  FrameLayout stage=new FrameLayout(this);stage.setBackgroundColor(BG);setContentView(stage);
  if(root.getParent() instanceof android.view.ViewGroup)((android.view.ViewGroup)root.getParent()).removeView(root);
  stage.addView(root,new FrameLayout.LayoutParams(-1,-1));
  root.setAlpha(0f);root.setScaleX(1.025f);root.setScaleY(1.025f);
  root.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(RIPPLE_MS).setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
  EnergyRipple overlay=new EnergyRipple();stage.addView(overlay,new FrameLayout.LayoutParams(-1,-1));unlockTransition=true;
  overlay.postDelayed(()->{if(!unlockTransition||!overlay.isAttachedToWindow())return;unlockTransition=false;if(unlocked&&foreground){stage.removeView(overlay);root.setAlpha(1f);root.setScaleX(1f);root.setScaleY(1f);if(pendingWidgetLog){pendingWidgetLog=false;entry(-1);}}else lockNow();},RIPPLE_MS);
 }
 class EnergyRipple extends View {
  final long started=SystemClock.uptimeMillis();final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
  EnergyRipple(){super(MainActivity.this);setClickable(true);setContentDescription("Opening My120 Hub");}
  void words(Canvas c,String s,float x,float y,float size,int color,int alpha,boolean bold){p.setStyle(Paint.Style.FILL);p.setTypeface(Typeface.create("sans-serif",bold?Typeface.BOLD:Typeface.NORMAL));p.setTextAlign(Paint.Align.CENTER);p.setTextSize(dp(size));p.setColor(color);p.setAlpha(alpha);c.drawText(s,x,y,p);}
  @Override protected void onDraw(Canvas c){super.onDraw(c);float w=getWidth(),h=getHeight(),cx=w/2f,cy=h/2f-dp(100);
   float t=Math.min(1f,(SystemClock.uptimeMillis()-started)/(float)RIPPLE_MS),ease=1-(1-t)*(1-t)*(1-t);
   int a=(int)(255*(1-t)*(1-t));c.drawColor((BG&0x00ffffff)|((int)(255*(1-t))*0x01000000));
   c.save();c.translate(cx,cy);c.scale(dp(1),dp(1));Path heart=new Path();heart.moveTo(0,33);heart.cubicTo(-12,24,-36,5,-36,-12);heart.cubicTo(-36,-34,-10,-39,0,-21);heart.cubicTo(10,-39,36,-34,36,-12);heart.cubicTo(36,5,12,24,0,33);heart.close();p.setStyle(Paint.Style.FILL);p.setColor(BLUE);p.setAlpha(a);c.drawPath(heart,p);Path ecg=new Path();ecg.moveTo(-25,0);ecg.lineTo(-12,0);ecg.lineTo(-6,-12);ecg.lineTo(3,14);ecg.lineTo(12,0);ecg.lineTo(25,0);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2.5f);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);p.setColor(Color.WHITE);p.setAlpha(a);c.drawPath(ecg,p);c.restore();
   words(c,"My120 Hub",cx,cy+dp(70),30,BLUE,a,true);words(c,"Know your numbers.",cx,cy+dp(94),14,MUTED,a,false);
   p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(2));p.setColor(BLUE);p.setAlpha((int)(185*(1-t)));float radius=dp(30)+(float)Math.hypot(w,h)*ease*.72f;c.drawCircle(cx,cy,radius,p);p.setAlpha(255);p.setStyle(Paint.Style.FILL);
   if(t<1&&unlockTransition&&isShown())postInvalidateOnAnimation();
  }
 }
 void authenticate(String title,Runnable success){
  if(authBusy)return;
  if(!deviceSecure()){toast("Set a secure device screen lock first.");return;}
  authBusy=true;
  if(Build.VERSION.SDK_INT>=30){
   try{
    authCancel=new android.os.CancellationSignal();
    android.hardware.biometrics.BiometricPrompt prompt=new android.hardware.biometrics.BiometricPrompt.Builder(this).setTitle(title).setSubtitle("Verify your identity").setAllowedAuthenticators(android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG|android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL).build();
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
  action(c,"Lock My120 now",()->{autoUnlockAttempted=true;lockNow();});add(c,"Account login, encrypted database and cloud sync are not yet implemented. Shared reports are not password-encrypted.",12,false);
 }

 private static final long AWAKENING_MS=3000L;
 private boolean onboardingWelcome=false;
 void finishAwakening(){
  if(!splashActive||isFinishing()||isDestroyed())return;
  if(onboardingWelcome&&unlocked)getPreferences(MODE_PRIVATE).edit().remove("welcomePending").apply();onboardingWelcome=false;splashActive=false;splashHandler.removeCallbacksAndMessages(null);show();
 }
 void launchWelcome(){applyAppearance();onboardingWelcome=true;splashActive=true;boolean motion=android.animation.ValueAnimator.areAnimatorsEnabled()&&companionMotion();if(motion){PulseSplash screen=new PulseSplash();screen.setContentDescription("Welcome to My120 Hub. Setup complete. Tap to continue.");screen.setOnClickListener(v->finishAwakening());screen.setFocusable(true);setContentView(screen);}else{LinearLayout panel=vertical();panel.setGravity(Gravity.CENTER);panel.setBackgroundColor(BG);panel.setPadding(dp(24),dp(24),dp(24),dp(24));TextView title=text("My120 Hub",32,BLUE,true);title.setGravity(Gravity.CENTER);panel.addView(title);TextView welcome=text(personal("Welcome"),24,INK,true);welcome.setGravity(Gravity.CENTER);panel.addView(welcome);TextView message=text("Setup complete. Know your numbers.",15,MUTED,false);message.setGravity(Gravity.CENTER);panel.addView(message);action(panel,"Continue",()->finishAwakening());setContentView(panel);}splashHandler.postDelayed(()->finishAwakening(),AWAKENING_MS);}
 void launchSplash(){applyAppearance();onboardingWelcome=false;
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
   p.setTypeface(Typeface.create("sans-serif",Typeface.NORMAL));p.setTextSize(14*unit);p.setTextAlign(Paint.Align.CENTER);p.setColor(MUTED);p.setAlpha(a);c.drawText(onboardingWelcome&&unlocked?"Setup complete. Know your numbers.":"Know your numbers.",cx,cy+151*unit,p);if(onboardingWelcome&&unlocked){p.setTextSize(18*unit);p.setColor(INK);p.setAlpha(a);String greeting=personal("Welcome");while(p.measureText(greeting)>w-dp(32)&&p.getTextSize()>9*unit)p.setTextSize(p.getTextSize()-unit);c.drawText(greeting,cx,cy+179*unit,p);}
   p.setTextSize(11*unit);p.setAlpha((int)(160*smooth((elapsed-500)/500f)*outgoing));c.drawText("Tap to skip",cx,h-dp(30),p);p.setAlpha(255);
   if(elapsed<AWAKENING_MS&&splashActive&&isShown())postInvalidateOnAnimation();
  }
 }

 LinearLayout vertical(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
 LinearLayout horizontal(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);return l;}
 GradientDrawable bg(int color,int rad){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(rad));return d;}
 TextView text(String s,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(size*(getPreferences(MODE_PRIVATE).getBoolean("largeText",false)?1.15f:1f));t.setTextColor(color);if(bold)t.setTypeface(null,Typeface.BOLD);t.setPadding(0,dp(4),0,dp(4));return t;}
 void add(LinearLayout l,String s,int size,boolean bold){l.addView(text(s,size,INK,bold));}
 Button button(String s,Runnable r){Button b=new Button(this);b.setAllCaps(false);b.setText(s);b.setTextColor(INK);b.setTextSize(14);b.setMinHeight(dp(48));b.setBackground(bg(PALE,12));b.setPadding(dp(8),dp(5),dp(8),dp(5));b.setOnClickListener(v->r.run());return b;}
 void action(LinearLayout l,String s,Runnable r){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(6);l.addView(button(s,r),p);}
 LinearLayout card(LinearLayout l,String title){LinearLayout c=vertical();c.setBackground(bg(SURFACE,18));c.setPadding(dp(16),dp(13),dp(16),dp(13));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(12);l.addView(c,p);if(!title.isEmpty())add(c,title,19,true);return c;}
 void show(){applyAppearance();if(splashActive||unlockTransition)return;if(!unlocked){showLocked();return;}if(!setupComplete()){showOnboarding();return;}if(getPreferences(MODE_PRIVATE).getBoolean("welcomePending",false)){launchWelcome();return;}updateHeroUnlocks();recordAchievements();root=vertical();root.setBackgroundColor(BG);root.setPadding(dp(10),dp(8),dp(10),dp(6));setContentView(root);root.addView(text("My120 Hub  ·  Know your numbers.",22,BLUE,true));root.addView(text("Alpha 0.6.10 • fictional test data only",12,INK,false));scroll=new ScrollView(this);scroll.setFillViewport(true);body=vertical();body.setPadding(0,dp(8),0,dp(8));scroll.addView(body);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));buildNavigation();switch(tab){case "Meds":meds();break;case "Routine":routine();break;case "Insights":insights();break;case "Streak":streak();break;case "Reports":reports();break;case "Privacy":privacy();break;case "Settings":settings();break;case "Hero":heroWardrobe();break;case "Weekly":weekly();break;case "ReminderCenter":reminderCenter();break;case "Cloud":myCloud();break;default:home();}if(pendingWidgetLog&&foreground&&!unlockTransition){pendingWidgetLog=false;root.post(()->{if(unlocked&&foreground&&!unlockTransition)entry(-1);});}}

 void goTo(String name){if(name.equals("Hero"))previewSkin=-1;if(name.equals("Home")&&pendingPulse.equals("idle"))pendingPulse="wave";tab=name;allBP=false;allMeds=false;show();if(unlocked&&body!=null&&android.animation.ValueAnimator.areAnimatorsEnabled()&&!splashActive&&!unlockTransition){body.setAlpha(.55f);body.animate().alpha(1f).setDuration(180).start();}}
 void quickLog(){new TrackedBuilder().setTitle("What would you like to log?").setItems(new String[]{"Blood pressure reading","Medication intake"},(d,which)->{if(which==0)entry(-1);else goTo("Routine");}).setNegativeButton("Cancel",null).show();}
 void moreMenu(){new TrackedBuilder().setTitle("More").setItems(new String[]{"MyRoutine","MyStreak","MyReports","MyHero","MyWeekly","Reminder centre","MyCloud","MySettings","MyPrivacy"},(d,which)->goTo(new String[]{"Routine","Streak","Reports","Hero","Weekly","ReminderCenter","Cloud","Settings","Privacy"}[which])).setNegativeButton("Cancel",null).show();}
 void buildNavigation(){
  nav=horizontal();nav.setGravity(Gravity.CENTER_VERTICAL);nav.setBackground(bg(SURFACE,22));nav.setPadding(dp(4),dp(5),dp(4),dp(5));nav.setElevation(dp(5));
  String[] labels={"Home","Meds","Log","Insights","More"};
  for(String name:labels){
   boolean central=name.equals("Log"),selected=name.equals(tab)||(name.equals("More")&&(tab.equals("Routine")||tab.equals("Streak")||tab.equals("Reports")||tab.equals("Privacy")||tab.equals("Settings")||tab.equals("Hero")||tab.equals("Weekly")||tab.equals("ReminderCenter")||tab.equals("Cloud")));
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
  String theme=getPreferences(MODE_PRIVATE).getString("palette","Serenity");if(!dark){if(theme.equals("Emerald")){BG=0xffedf7f4;PALE=0xffd9eee8;BLUE=0xff258778;INK=0xff22493f;}else if(theme.equals("Royal")){BG=0xfff4f0fb;PALE=0xffe7ddf5;BLUE=0xff8054bb;INK=0xff453365;}else if(theme.equals("Ocean")){BG=0xffeaf5fb;PALE=0xffd4ebf7;BLUE=0xff2785b2;INK=0xff214a60;}}else if(theme.equals("Obsidian")){BG=0xff111111;SURFACE=0xff242424;PALE=0xff3b3425;BLUE=0xffe8c774;INK=0xfffafafa;MUTED=0xffd0c5ad;}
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
 void finishSetup(){getPreferences(MODE_PRIVATE).edit().putBoolean("initialSetupComplete",true).putBoolean("welcomePending",true).remove("onboardingStep").apply();tab="Home";((android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(getWindow().getDecorView().getWindowToken(),0);syncReminders();show();}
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
 LinearLayout sound=card(body,"Alarm & sound");android.content.SharedPreferences sp=ReminderReceiver.soundPrefs(this);
 Switch audible=new Switch(this);audible.setText("Audible alarm");audible.setTextColor(INK);audible.setChecked(ReminderReceiver.audible(this));sound.addView(audible);audible.setOnCheckedChangeListener((v,on)->{sp.edit().putBoolean("audible",on).apply();if(on)askNotifications();else stopService(new Intent(this,ReminderAlarmService.class));});
 add(sound,"When enabled, reminders ring using your device's alarm tone and alarm volume for up to 60 seconds. Otherwise reminders use notification settings.",13,false);
 Switch vibrate=new Switch(this);vibrate.setText("Alarm vibration");vibrate.setTextColor(INK);vibrate.setChecked(ReminderReceiver.vibration(this));sound.addView(vibrate);vibrate.setOnCheckedChangeListener((v,on)->sp.edit().putBoolean("vibration",on).apply());
 Button snooze=button("Snooze · "+ReminderReceiver.snoozeMinutes(this)+" minutes ▾",()->{});sound.addView(snooze);snooze.setOnClickListener(v->{PopupMenu menu=new PopupMenu(this,snooze);for(int n:new int[]{5,10,15})menu.getMenu().add(0,n,n,n+" minutes");menu.setOnMenuItemClickListener(item->{sp.edit().putInt("snooze",item.getItemId()).apply();snooze.setText("Snooze · "+item.getItemId()+" minutes ▾");return true;});menu.show();});
 action(sound,"Test alarm now",()->{if(!ReminderReceiver.canNotify(this)){askNotifications();toast("Allow notifications before testing the alarm.");return;}ReminderAlarmService.channel(this);NotificationChannel alarmChannel=getSystemService(NotificationManager.class).getNotificationChannel(ReminderAlarmService.CHANNEL);if(alarmChannel==null||alarmChannel.getImportance()==NotificationManager.IMPORTANCE_NONE){toast("Enable the My120 audible alarms notification category first.");return;}ReminderReceiver.ring(this,"test");toast("Test alarm started. Dismiss from the notification or tap Stop alarm.");});
 action(sound,"Stop alarm",()->stopService(new Intent(this,ReminderAlarmService.class)));
 action(sound,"Alarm notification settings",()->{ReminderAlarmService.channel(this);startActivity(new Intent(android.provider.Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE,getPackageName()).putExtra(android.provider.Settings.EXTRA_CHANNEL_ID,ReminderAlarmService.CHANNEL));});
 add(sound,"Check alarm volume and Do Not Disturb settings if no sound plays. Snooze and dismiss do not confirm any medication dose.",12,false);
 action(c,"Notification permissions",()->askNotifications());
 add(c,ReminderReceiver.exact(this)?"Precise alarm permission available. Delivery may still depend on device settings.":"Approximate delivery enabled. Android may delay reminders.",13,false);
 if(Build.VERSION.SDK_INT>=31&&!ReminderReceiver.exact(this))action(c,"Allow precise alarms",()->{try{startActivity(new Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,Uri.parse("package:"+getPackageName())));}catch(Exception e){toast("Open Android settings to manage alarms.");}});
 add(c,"Notifications are private and do not show medicine names, doses or readings. Tap to open your routine after authentication. Reminders are not a guarantee of timely dosing.",12,false);
 }

 org.json.JSONObject cloudSession=null; boolean cloudBusy=false; int cloudEpoch=0; String cloudStatus="";
 interface CloudWork {org.json.JSONObject run() throws Exception;}
 interface CloudDone {void done(org.json.JSONObject value) throws Exception;}
 void cloudTask(CloudWork work,CloudDone result){
  if(cloudBusy||!unlocked||!foreground)return;
  cloudBusy=true;int epoch=cloudEpoch;cloudStatus="Working securely…";show();
  new Thread(()->{org.json.JSONObject value=null;Exception error=null;try{value=work.run();}catch(Exception ex){error=ex;}final org.json.JSONObject data=value;final Exception failure=error;
   runOnUiThread(()->{cloudBusy=false;if(isDestroyed()||!unlocked||!foreground||cloudEpoch!=epoch)return;cloudStatus="";try{if(failure!=null)throw failure;result.done(data);}catch(Exception ex){cloudStatus=ex instanceof javax.crypto.AEADBadTagException?"Incorrect recovery passphrase or damaged backup.":ex instanceof IOException&&ex.getMessage()!=null?ex.getMessage():"Operation failed. No local records were replaced.";toast(cloudStatus);}if("Cloud".equals(tab)&&!isDestroyed()&&unlocked)show();});
  },"My120-cloud").start();
 }
 void myCloud(){
  LinearLayout header=card(body,"MyCloud");add(header,"Your health. Your data. Your control.",15,false);add(header,"Experimental · fictional test data only",13,true);add(header,"Optional encrypted cloud backup. Everything else works offline.",14,false);if(!cloudStatus.isEmpty())add(header,cloudStatus,14,true);
  if(cloudBusy){add(header,"Please keep this screen open.",14,false);return;}
  if(cloudSession==null){action(header,"Create cloud account",()->cloudLogin(true));action(header,"Sign in",()->cloudLogin(false));add(header,"Account registration sends your email and account password to the authentication provider over HTTPS. No health records upload during sign-in. Signing in again disables any previous AutoProtect schedule.",13,false);}
  else{add(header,"Signed in · Session is cleared when the app locks.",14,true);LinearLayout b=card(body,"Encrypted backup");add(b,"Includes blood pressure, medications, stock, intake history and selected preferences. One cloud snapshot per account. A new backup replaces the previous cloud snapshot.",14,false);action(b,"Back up now",()->cloudPass(false));action(b,"Verify backup",()->verifyCloudBackup());action(b,"Test disaster recovery",()->rehearseCloudRecovery());action(b,"Preview & restore backup",()->cloudPass(true));action(b,"Delete cloud backup",()->new TrackedBuilder().setTitle("Delete cloud backup?").setMessage("This removes your current cloud snapshot, not records on this phone. Provider backups may retain copies temporarily.").setNegativeButton("Cancel",null).setPositiveButton("Delete",(d,w)->{final org.json.JSONObject session=cloudSession;if(session!=null)cloudTask(()->{AutoProtect.disable(this);CloudBackup.delete(session);return new org.json.JSONObject();},x->{cloudStatus="Cloud snapshot deleted.";});}).show());action(b,"Sign out",()->{final org.json.JSONObject session=cloudSession;cloudSession=null;cloudEpoch++;if(session!=null)cloudTask(()->{AutoProtect.disable(this);CloudBackup.logout(session);return new org.json.JSONObject();},x->{cloudStatus="Signed out.";});else show();});}
  autoProtectPanel();
  LinearLayout info=card(body,"Recovery protection");add(info,"Use a unique recovery passphrase of at least 16 characters. Keep it in a password manager. My120 cannot recover a lost passphrase. Do not use your account password as the recovery passphrase.",14,false);add(info,"Restore is available only when no BP, medication or intake records exist locally. AutoProtect is optional; multi-device sync is not enabled.",13,false);action(info,"Run encryption security tests",()->runCloudSecurityTest());action(info,"Test secure credential vault",()->testCloudVault());action(info,"Continue offline",()->goTo("Home"));
 }
 EditText cloudSecret(LinearLayout l,String label){EditText e=field(l,label,"",android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);e.setSingleLine(true);e.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);return e;}
 void cloudLogin(boolean register){LinearLayout l=form();EditText email=field(l,"Email address","",android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);EditText pass=cloudSecret(l,"Account password");add(l,register?"Use a unique password (at least 12 characters). Verify your email if requested, then sign in.":"Your account password is separate from your recovery passphrase.",13,false);
 AlertDialog d=new TrackedBuilder().setTitle(register?"Create cloud account":"Sign in to MyCloud").setView(l).setNegativeButton("Cancel",null).setPositiveButton(register?"Create":"Sign in",null).create();d.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);d.show();d.getButton(-1).setOnClickListener(v->{String e=val(email),p=pass.getText().toString();if(!e.contains("@")||p.isEmpty()||(register&&p.length()<12)){toast("Enter a valid email and password.");return;}pass.setText("");d.dismiss();cloudTask(()->{if(AutoProtect.enabled(this))AutoProtect.disable(this);return CloudBackup.login(e,p,register);},s->{if(s.optString("access_token","").isEmpty()){cloudStatus="Check your email for verification, then sign in. No health data uploaded.";return;}CloudBackup.owner(s);CloudBackup.token(s);cloudSession=s;cloudStatus="Signed in securely.";});});}
 static final String[] CLOUD_PREFS={"firstName","targetSys","targetDia","skin","skinMask","achievementMask","weeklyGoal","palette","appearance","largeText","haptic","companion","companionMotion","home_trend","home_routine","home_pulse","home_rings","home_weekly","home_history","bpReminder0","bpReminder1","bpTime0","bpTime1","medReminders"};
 org.json.JSONObject cloudPreferences() throws Exception{org.json.JSONObject p=new org.json.JSONObject();Map<String,?> all=getPreferences(MODE_PRIVATE).getAll();for(String k:CLOUD_PREFS){Object value=all.get(k);if(value instanceof String||value instanceof Integer||value instanceof Boolean)p.put(k,value);}org.json.JSONObject sound=new org.json.JSONObject();for(String k:new String[]{"audible","vibration","snooze"}){Object value=ReminderReceiver.soundPrefs(this).getAll().get(k);if(value instanceof Boolean||value instanceof Integer)sound.put(k,value);}return new org.json.JSONObject().put("app",p).put("sound",sound);}
 void restoreCloudPreferences(org.json.JSONObject snapshot){org.json.JSONObject all=snapshot.optJSONObject("preferences");if(all==null)return;org.json.JSONObject p=all.optJSONObject("app");if(p!=null){android.content.SharedPreferences.Editor e=getPreferences(MODE_PRIVATE).edit();for(String k:CLOUD_PREFS){Object v=p.opt(k);if(v instanceof String)e.putString(k,(String)v);else if(v instanceof Integer)e.putInt(k,(Integer)v);else if(v instanceof Boolean)e.putBoolean(k,(Boolean)v);}e.apply();}org.json.JSONObject sound=all.optJSONObject("sound");if(sound!=null){android.content.SharedPreferences.Editor e=ReminderReceiver.soundPrefs(this).edit();for(String k:new String[]{"audible","vibration","snooze"}){Object v=sound.opt(k);if(v instanceof Boolean)e.putBoolean(k,(Boolean)v);else if(v instanceof Integer)e.putInt(k,(Integer)v);}e.apply();}syncReminders();}
 void cloudPass(boolean restore){if(cloudSession==null||cloudBusy)return;if(AutoProtect.enabled(this)){toast("Disable AutoProtect before manual backup or restore.");return;}if(restore&&!CloudBackup.empty(db)){toast("Restore is restricted to a new or empty installation. Existing records are protected.");return;}LinearLayout l=form();EditText pass=cloudSecret(l,"Recovery passphrase");EditText confirm=restore?null:cloudSecret(l,"Repeat recovery passphrase");add(l,restore?"Your original recovery passphrase is required. Preview the records before confirming restore.":"This replaces your existing cloud snapshot. Save your recovery passphrase securely; it cannot be reset.",14,false);
 AlertDialog d=new TrackedBuilder().setTitle(restore?"Decrypt cloud backup":"Create encrypted backup").setView(l).setNegativeButton("Cancel",null).setPositiveButton(restore?"Preview":"Encrypt & upload",null).create();d.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);d.show();d.getButton(-1).setOnClickListener(v->{String raw=pass.getText().toString();if(raw.length()<16||(!restore&&!raw.equals(confirm.getText().toString()))){toast("Use at least 16 characters; confirmation must match.");return;}final char[] secret=raw.toCharArray();pass.setText("");if(confirm!=null)confirm.setText("");final org.json.JSONObject session=cloudSession;d.dismiss();if(session==null){Arrays.fill(secret,'\0');return;}if(restore){cloudTask(()->{try{return CloudBackup.decrypt(CloudBackup.download(session).getString("envelope"),secret,CloudBackup.owner(session));}finally{Arrays.fill(secret,'\0');}},snapshot->previewCloudRestore(snapshot));}else{final org.json.JSONObject preferences;try{preferences=cloudPreferences();}catch(Exception ex){Arrays.fill(secret,'\0');toast("Unable to prepare preferences.");return;}cloudTask(()->{try{org.json.JSONObject snapshot=CloudBackup.snapshot(db).put("preferences",preferences);if(snapshot.getJSONArray("bp").length()+snapshot.getJSONArray("med").length()+snapshot.getJSONArray("intake").length()==0)throw new IOException("Empty health database cannot replace a cloud backup.");CloudBackup.upload(session,CloudBackup.encrypt(snapshot,secret,CloudBackup.owner(session)));return new org.json.JSONObject();}finally{Arrays.fill(secret,'\0');}},x->{cloudStatus="Encrypted backup uploaded successfully.";toast(cloudStatus);});}});}
 void autoProtectPanel(){
  LinearLayout a=card(body,"MyCloud AutoProtect");
  android.content.SharedPreferences p=AutoProtect.prefs(this);boolean enabled=AutoProtect.enabled(this);
  add(a,enabled?"Automatic protection active":"Automatic protection disabled",17,true);
  add(a,p.getString("status","Manual backups only"),14,false);
  long last=p.getLong("last",0);if(last>0)add(a,"Last successful upload: "+new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm",Locale.US).format(new java.util.Date(last)),13,false);
  if(enabled){
   add(a,(p.getBoolean("weekly",false)?"Weekly":"Daily")+" · "+(p.getBoolean("wifi",true)?"Unmetered network only":"Any network")+(p.getBoolean("charging",false)?" · Charging only":""),14,false);
   action(a,"Request test backup",()->{toast(AutoProtect.scheduleTest(this)?"Test job requested. Android runs it when constraints are met.":"Unable to schedule test job.");show();});action(a,"Refresh backup status",()->show());action(a,"Disable automatic backups",()->cloudTask(()->{AutoProtect.disable(this);return new org.json.JSONObject();},x->{cloudStatus="Automatic backups disabled; stored credentials removed.";}));
  }else if(cloudSession!=null)action(a,"Enable AutoProtect",()->configureAutoProtect());
  else add(a,"Sign in and create a matching manual backup before enabling.",13,false);
  add(a,"Opt-in only. Android chooses actual run times. Your recovery passphrase and refresh token are encrypted in the device vault for unattended use, including while the app is locked. Disabling stops future jobs. A running request may finish.",13,false);
 }
 void configureAutoProtect(){
  if(cloudSession==null||cloudBusy)return;
  LinearLayout l=form();EditText pass=cloudSecret(l,"Existing recovery passphrase");
  Switch weekly=new Switch(this);weekly.setText("Weekly instead of daily");weekly.setTextColor(INK);l.addView(weekly);
  Switch wifi=new Switch(this);wifi.setText("Unmetered network only");wifi.setChecked(true);wifi.setTextColor(INK);l.addView(wifi);
  Switch charging=new Switch(this);charging.setText("Only while charging");charging.setTextColor(INK);l.addView(charging);
  add(l,"Requires a current matching manual backup. This device will store encrypted recovery credentials to make unattended uploads. A changed cloud snapshot pauses protection. Keep your recovery passphrase separately.",14,false);
  AlertDialog d=new TrackedBuilder().setTitle("Enable AutoProtect?").setView(l).setNegativeButton("Cancel",null).setPositiveButton("Enable",null).create();d.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);d.show();
  d.getButton(-1).setOnClickListener(v->{String raw=pass.getText().toString();if(raw.length()<16){toast("Enter your existing recovery passphrase.");return;}char[] secret=raw.toCharArray();pass.setText("");final org.json.JSONObject session=cloudSession;boolean w=weekly.isChecked(),n=wifi.isChecked(),ch=charging.isChecked();d.dismiss();if(session==null){Arrays.fill(secret,'\0');return;}cloudTask(()->{try{AutoProtect.enable(this,session,secret,w,n,ch);return new org.json.JSONObject();}finally{Arrays.fill(secret,'\0');}},x->{cloudStatus="AutoProtect enabled.";});});
 }
 void testCloudVault(){
  cloudTask(()->CloudVault.selfTest(),report->{
   if(!unlocked||!foreground||!"Cloud".equals(tab))return;
   String[] keys={"roundtrip","unique","nonexportable","wrong","tamper","removed"};
   String[] names={"Credential encryption and decryption","Unique encryption nonces","Key cannot be exported","Wrong account rejected","Tampering rejected","Deleted key cannot decrypt"};
   LinearLayout l=form();int passed=0;for(int i=0;i<keys.length;i++){boolean ok=report.getBoolean(keys[i]);if(ok)passed++;l.addView(text((ok?"PASS · ":"FAIL · ")+names[i],14,ok?GREEN:ORANGE,true));}
   cloudStatus="Credential vault test: "+passed+"/"+keys.length;add(l,cloudStatus,18,true);add(l,"Synthetic credentials only. Automatic backups are not enabled. No live credentials or health records were changed.",13,false);
   AlertDialog d=new TrackedBuilder().setTitle("Android Keystore test").setView(l).setPositiveButton("Done",null).create();d.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);d.show();
  });
 }
 void runCloudSecurityTest(){
  cloudTask(()->CloudBackup.securitySelfTest(),report->{
   if(!unlocked||!foreground||!"Cloud".equals(tab))return;
   int passed=report.getInt("passed"),total=report.getInt("total");cloudStatus="Encryption self-test: "+passed+"/"+total;
   LinearLayout l=form();l.addView(text(cloudStatus,19,passed==total?GREEN:ORANGE,true));
   org.json.JSONArray tests=report.getJSONArray("checks");for(int i=0;i<tests.length();i++){org.json.JSONObject check=tests.getJSONObject(i);boolean ok=check.getBoolean("pass");l.addView(text((ok?"PASS · ":"FAIL · ")+check.getString("name"),14,ok?GREEN:ORANGE,true));}
   add(l,"Synthetic offline tests only. No local health records or cloud snapshots were used or changed.",13,false);
   ScrollView panel=new ScrollView(this);panel.addView(l);AlertDialog d=new TrackedBuilder().setTitle("Encryption security test").setView(panel).setPositiveButton("Done",null).create();d.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);d.show();
  });
 }
 void rehearseCloudRecovery(){
  if(cloudSession==null||cloudBusy||!foreground||!unlocked)return;
  LinearLayout l=form();EditText pass=cloudSecret(l,"Recovery passphrase");
  add(l,"Restore the encrypted snapshot into a temporary in-memory database using the same health-table schema and restore engine as a new installation. No live records, preferences, alarms or cloud data will be modified.",14,false);
  AlertDialog d=new TrackedBuilder().setTitle("Test disaster recovery").setView(l).setNegativeButton("Cancel",null).setPositiveButton("Run test",null).create();d.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);d.show();
  d.getButton(-1).setOnClickListener(v->{String raw=pass.getText().toString();if(raw.length()<16){toast("Enter your recovery passphrase (at least 16 characters).");return;}final char[] secret=raw.toCharArray();pass.setText("");final org.json.JSONObject session=cloudSession;d.dismiss();if(session==null||!foreground||!unlocked){Arrays.fill(secret,'\0');return;}
   cloudTask(()->{try{org.json.JSONObject row=CloudBackup.download(session);org.json.JSONObject remote=CloudBackup.decrypt(row.getString("envelope"),secret,CloudBackup.owner(session));return CloudBackup.rehearse(remote,row.optString("updated_at","Unknown"));}finally{Arrays.fill(secret,'\0');}},report->showRecoveryRehearsal(report));
  });
 }
 void showRecoveryRehearsal(org.json.JSONObject report)throws Exception{
  if(!unlocked||!foreground||!"Cloud".equals(tab))return;
  boolean passed=report.getBoolean("allMatch");cloudStatus=passed?"Recovery simulation passed":"Recovery simulation needs review";
  LinearLayout l=form();l.addView(text(passed?"Recovery rehearsal passed":"Recovery rehearsal needs review",19,passed?GREEN:ORANGE,true));add(l,"Cloud snapshot: "+report.getString("updatedAt"),13,false);
  org.json.JSONArray sections=report.getJSONArray("sections");String[] names={"Blood pressure readings","Medication schedules and stock","Medication intake history"};
  for(int i=0;i<sections.length();i++){org.json.JSONObject s=sections.getJSONObject(i);LinearLayout panel=card(l,names[i]);add(panel,"Backup: "+s.getInt("cloud")+" · Restored: "+s.getInt("restored"),14,false);panel.addView(text(s.getBoolean("match")?"Contents match":"Contents differ",15,s.getBoolean("match")?GREEN:ORANGE,true));}
  add(l,report.getBoolean("repeatBlocked")?"PASS · Repeat restore blocked on occupied database":"REVIEW · Repeat restore not verified",14,true);
  add(l,report.getBoolean("scratchUnchanged")?"PASS · Simulated records unchanged after repeat attempt":"FAIL · Simulated records changed",14,true);
  add(l,report.getBoolean("rollbackPassed")?"PASS · Invalid restore rolled back completely":"FAIL · Rollback test",14,true);
  add(l,report.getBoolean("preferencesPresent")?"Selected preferences present in snapshot (not applied)":"No selected preferences found",14,false);
  add(l,"Temporary databases closed. Live records and cloud snapshot were not modified. Actual new-device recovery, preferences application, alarm scheduling and account isolation still require testing.",13,false);
  ScrollView panel=new ScrollView(this);panel.addView(l);AlertDialog d=new TrackedBuilder().setTitle("Disaster recovery test result").setView(panel).setPositiveButton("Done",null).create();d.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);d.show();
 }
 void verifyCloudBackup(){
  if(cloudSession==null||cloudBusy||!foreground||!unlocked)return;
  LinearLayout l=form();EditText pass=cloudSecret(l,"Recovery passphrase");
  add(l,"Download and decrypt your existing backup, then compare it with this device. No records or backup contents will be changed.",14,false);
  AlertDialog d=new TrackedBuilder().setTitle("Verify encrypted backup").setView(l).setNegativeButton("Cancel",null).setPositiveButton("Verify",null).create();d.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);d.show();
  d.getButton(-1).setOnClickListener(v->{String raw=pass.getText().toString();if(raw.length()<16){toast("Enter your recovery passphrase (at least 16 characters).");return;}final char[] secret=raw.toCharArray();pass.setText("");final org.json.JSONObject session=cloudSession;d.dismiss();if(session==null||!foreground||!unlocked){Arrays.fill(secret,'\0');return;}
   final org.json.JSONObject preferences;try{preferences=cloudPreferences();}catch(Exception ex){Arrays.fill(secret,'\0');toast("Unable to prepare local preferences.");return;}
   cloudTask(()->{try{org.json.JSONObject row=CloudBackup.download(session);org.json.JSONObject remote=CloudBackup.decrypt(row.getString("envelope"),secret,CloudBackup.owner(session));org.json.JSONObject local=CloudBackup.snapshot(db).put("preferences",preferences);return CloudBackup.compare(remote,local,row.optString("updated_at","Unknown"));}finally{Arrays.fill(secret,'\0');}},report->showCloudVerification(report));
  });
 }
 void showCloudVerification(org.json.JSONObject report)throws Exception{
  if(!unlocked||!foreground||!"Cloud".equals(tab))return;
  boolean all=report.getBoolean("allMatch");cloudStatus=all?"Backup verified · Matches device":"Backup decrypted · Differences found";
  LinearLayout l=form();add(l,"Authenticated decryption passed",18,true);add(l,"Cloud snapshot: "+report.getString("updatedAt"),13,false);
  org.json.JSONArray sections=report.getJSONArray("sections");String[] names={"Blood pressure readings","Medication schedules and stock","Medication intake history"};
  for(int i=0;i<sections.length();i++){org.json.JSONObject s=sections.getJSONObject(i);LinearLayout panel=card(l,names[i]);add(panel,"Cloud: "+s.getInt("cloud")+" · Device: "+s.getInt("local"),14,false);TextView status=text(s.getBoolean("match")?"Contents match":"Contents differ",15,s.getBoolean("match")?GREEN:ORANGE,true);panel.addView(status);}
  add(l,report.getBoolean("preferencesMatch")?"Selected preferences match":"Selected preferences differ",15,true);
  add(l,all?"The saved snapshot matches the compared local data.":"The backup is readable, but local records or settings may have changed since it was created.",14,false);
  add(l,"No records were restored, replaced or uploaded. This is not a full restore test.",13,false);
  ScrollView panel=new ScrollView(this);panel.addView(l);AlertDialog d=new TrackedBuilder().setTitle("Backup verification result").setView(panel).setPositiveButton("Done",null).create();d.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);d.show();
 }
 void previewCloudRestore(org.json.JSONObject snapshot)throws Exception{String message=snapshot.getJSONArray("bp").length()+" blood pressure readings\n"+snapshot.getJSONArray("med").length()+" medication schedules\n"+snapshot.getJSONArray("intake").length()+" intake records\n\nRestore into this empty installation? Selected preferences and reminder schedules will also be applied. Review medication settings after restoring.";AlertDialog d=new TrackedBuilder().setTitle("Preview restored records").setMessage(message).setNegativeButton("Cancel",null).setPositiveButton("Restore",(x,y)->{if(!unlocked||!foreground||cloudSession==null)return;try{CloudBackup.restore(db,snapshot);restoreCloudPreferences(snapshot);cloudStatus="Restore complete. Review your records and reminder settings.";show();}catch(Exception ex){toast("Restore could not complete. Check local records before retrying.");}}).create();d.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);d.show();}
 void settings(){LinearLayout target=card(body,"My BP Target");add(target,targetText(),18,true);action(target,"Configure doctor-prescribed target",()->targetSettings());LinearLayout profile=card(body,"MyProfile");add(profile,firstName().isEmpty()?"Personalise your greetings with your first name.":personal("Welcome"),16,true);action(profile,"Edit first name",()->profileForm());LinearLayout c=card(body,"MySettings");add(c,"Appearance",17,true);String mode=getPreferences(MODE_PRIVATE).getString("appearance","System");for(String name:new String[]{"Light","Dark","System"})action(c,(name.equals(mode)?"✓ ":"")+name,()->{getPreferences(MODE_PRIVATE).edit().putString("appearance",name).apply();show();});
  LinearLayout customization=card(body,"Personalisation");String palette=getPreferences(MODE_PRIVATE).getString("palette","Serenity");Button paletteButton=button(palette+" ▾",()->{});customization.addView(paletteButton);paletteButton.setOnClickListener(v->{PopupMenu menu=new PopupMenu(this,paletteButton);for(String name:new String[]{"Serenity","Midnight","Emerald","Royal","Obsidian","Ocean"})menu.getMenu().add(name);menu.setOnMenuItemClickListener(item->{String name=item.getTitle().toString();getPreferences(MODE_PRIVATE).edit().putString("palette",name).putString("appearance",name.equals("Midnight")||name.equals("Obsidian")?"Dark":"Light").apply();show();return true;});menu.show();});for(String key:new String[]{"largeText","haptic"}){Switch s=new Switch(this);s.setText(key.equals("largeText")?"Larger text":"Haptic feedback");s.setTextColor(INK);s.setChecked(getPreferences(MODE_PRIVATE).getBoolean(key,key.equals("haptic")));customization.addView(s);s.setOnCheckedChangeListener((v,on)->{getPreferences(MODE_PRIVATE).edit().putBoolean(key,on).apply();show();});}LinearLayout dashboard=card(body,"Customise MyToday");String[] keys={"trend","routine","pulse","rings","weekly","history"},labels={"BP mini chart","Today’s routine","Pulse companion","Health rings","Weekly recap","Recent history"};for(int i=0;i<keys.length;i++){final String key=keys[i];Switch sw=new Switch(this);sw.setText(labels[i]);sw.setTextColor(INK);sw.setChecked(homeOption(key));dashboard.addView(sw);sw.setOnCheckedChangeListener((v,on)->getPreferences(MODE_PRIVATE).edit().putBoolean("home_"+key,on).apply());}action(dashboard,"Weekly monitoring goal",()->new TrackedBuilder().setTitle("Monitoring days per week").setItems(new String[]{"3 days","5 days","7 days"},(d,w)->{getPreferences(MODE_PRIVATE).edit().putInt("weeklyGoal",new int[]{3,5,7}[w]).apply();show();}).show());
  LinearLayout hero=card(body,"My Companion");add(hero,"Pulse is optional. Health tracking works without the mascot.",14,false);
  Switch enabled=new Switch(this);enabled.setText("Show Pulse");enabled.setTextColor(INK);enabled.setChecked(companionEnabled());hero.addView(enabled);enabled.setOnCheckedChangeListener((v,on)->{getPreferences(MODE_PRIVATE).edit().putBoolean("companion",on).apply();show();});
  Switch motion=new Switch(this);motion.setText("Character animations");motion.setTextColor(INK);motion.setChecked(getPreferences(MODE_PRIVATE).getBoolean("companionMotion",true));hero.addView(motion);motion.setOnCheckedChangeListener((v,on)->getPreferences(MODE_PRIVATE).edit().putBoolean("companionMotion",on).apply());
  add(hero,pulseAssets.available()?"Approved artwork installed · Offline":"Install the approved Pulse animation pack to enable the character.",14,false);if(!pulseAssets.bundled())action(hero,pulseAssets.available()?"Replace Pulse animation pack":"Import Pulse animation pack",()->pickPulsePack());action(hero,"Open MyHero wardrobe",()->openWardrobe());
  action(card(body,"Security"),"Open MyPrivacy",()->goTo("Privacy"));
 }
 void homePulse(){if(!companionEnabled())return;LinearLayout c=card(body,"");int hour=LocalTime.now().getHour();String greeting=personal(hour<12?"Good morning":hour<18?"Good afternoon":"Good evening")+"!";LinearLayout r=horizontal();r.setGravity(Gravity.CENTER_VERTICAL);c.addView(r);LinearLayout words=vertical();r.addView(words,new LinearLayout.LayoutParams(0,-2,1));add(words,"Pulse",21,true);add(words,pulseMessage(),14,false);
  if(pulseAssets.available()){PulseAssets.Player player=new PulseAssets.Player(this,pulseAssets,skin(),companionMotion(),true);r.addView(player,new LinearLayout.LayoutParams(dp(125),dp(130)));player.play(pendingPulse);pendingPulse="idle";add(words,"Tap Pulse to interact.",12,false);}else{add(words,"Install the approved animation pack in MySettings.",12,false);}
  action(words,"Open MyHero",()->openWardrobe());
 }

 void openWardrobe(){if(!unlocked){showLocked();return;}previewSkin=skin();goTo("Hero");}
 void heroWardrobe(){
  final int mask=unlockedSkins();int selected=previewSkin>=0&&previewSkin<PulseAssets.SKINS.length?previewSkin:skin();
  LinearLayout heading=card(body,"MyHero · Wardrobe");action(heading,"‹ Back to Home",()->goTo("Home"));
  add(heading,pulseMessage(),15,true);int best=bestMonitoringStreak();for(int i=1;i<PulseAssets.MILESTONES.length;i++){if((mask&(1<<i))==0){add(heading,"Next evolution: "+PulseAssets.SKINS[i]+" · "+best+"/"+PulseAssets.MILESTONES[i]+" days (best streak)",13,false);ProgressBar progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);progress.setMax(PulseAssets.MILESTONES[i]);progress.setProgress(Math.min(best,PulseAssets.MILESTONES[i]));heading.addView(progress);break;}}add(heading,"Choose any skin to see its animated preview. Earned skins can be equipped permanently.",14,false);
  LinearLayout preview=card(body,"");LinearLayout collection=card(body,"Skin collection");
  final Button[] choices=new Button[PulseAssets.SKINS.length];
  final java.util.function.IntConsumer render=k->{
   previewSkin=k;preview.removeAllViews();boolean earned=(unlockedSkins()&(1<<k))!=0;boolean equipped=k==skin();
   add(preview,PulseAssets.SKINS[k],21,true);
   if(pulseAssets.available()){
    PulseAssets.Player player=new PulseAssets.Player(this,pulseAssets,k,companionMotion(),true);
    preview.addView(player,new LinearLayout.LayoutParams(-1,dp(220)));player.play("wave");
    action(preview,"Preview "+PulseAssets.POWERS[k],()->player.play("power"));
   }else add(preview,"Pulse artwork is unavailable in this installation. Install the latest bundled APK.",14,false);
   add(preview,equipped?"Currently equipped":earned?"Unlocked · Ready to equip":"Locked · Unlock at "+PulseAssets.MILESTONES[k]+" consecutive monitoring days",14,true);
   if(earned&&!equipped)action(preview,"Equip "+PulseAssets.SKINS[k],()->{getPreferences(MODE_PRIVATE).edit().putInt("skin",k).apply();toast(PulseAssets.SKINS[k]+" equipped");for(int j=0;j<choices.length;j++)if(choices[j]!=null)choices[j].setText(((unlockedSkins()&(1<<j))!=0?"✓ ":"🔒 ")+PulseAssets.SKINS[j]+(j==k?" · Equipped":" · "+(j==0?"Default":PulseAssets.MILESTONES[j]+" days")));goTo("Hero");});
   else if(equipped)add(preview,"✓ This skin is active on Home and at launch.",13,false);
   else add(preview,"You can preview this skin now. Continue your usual monitoring routine to unlock it.",13,false);
   add(preview,"Guardian aura and signature effect: "+PulseAssets.POWERS[k]+". Custom costume artwork is not yet available.",12,false);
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

 int lifetimeDays(){try(Cursor r=q("SELECT COUNT(DISTINCT substr(at,1,10)) FROM bp WHERE substr(at,1,10)<=?",today())){return r.moveToFirst()?r.getInt(0):0;}}
 int currentMonitoringStreak(){Set<String> days=new HashSet<>();try(Cursor r=q("SELECT DISTINCT substr(at,1,10) FROM bp WHERE substr(at,1,10)<=?",today())){while(r.moveToNext())days.add(r.getString(0));}LocalDate d=LocalDate.now();if(!days.contains(d.toString()))d=d.minusDays(1);int count=0;while(days.contains(d.toString())){count++;d=d.minusDays(1);}return count;}
 boolean homeOption(String key){return getPreferences(MODE_PRIVATE).getBoolean("home_"+key,true);}
 String pulseMessage(){DailyProgress p=dailyProgress();if(p.bpCount==0)return "I'm here when you're ready to record today's reading.";if(p.scheduled>0&&p.taken<p.scheduled)return "Your reading is recorded. Follow your prescribed medication schedule.";return "You've made time for your health today. Every recorded day matters.";}
 void home(){
  LinearLayout greeting=card(body,"");LinearLayout row=horizontal();row.setGravity(Gravity.CENTER_VERTICAL);LinearLayout words=vertical();row.addView(words,new LinearLayout.LayoutParams(0,-2,1));add(words,LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, d MMMM",Locale.getDefault())),13,false);int h=LocalTime.now().getHour();add(words,personal(h<12?"Good morning":h<18?"Good afternoon":"Good evening")+".",24,true);add(words,"Small steps. Stronger heart.",13,false);Button reminders=button("Reminders",()->goTo("ReminderCenter"));row.addView(reminders,new LinearLayout.LayoutParams(-2,dp(48)));greeting.addView(row);
  LinearLayout c=card(body,"");c.setBackground(bg(0xff315fae,20));c.addView(text("Latest blood pressure",14,0xffdce8fc,false));boolean has=false;try(Cursor r=q("SELECT * FROM bp ORDER BY at DESC,id DESC LIMIT 1")){if(r.moveToFirst()){has=true;int s=r.getInt(2),d=r.getInt(3);c.addView(text(reading(r),34,Color.WHITE,true));c.addView(text(assessment().assess(s,d),17,Color.WHITE,true));c.addView(text("Clinical: "+category(s,d),14,Color.WHITE,false));c.addView(text(r.getString(1)+(r.isNull(4)?"":" · Pulse "+r.getInt(4)+" bpm"),12,0xffe2ecff,false));if(s>180||d>120)c.addView(text("Severely high reading. If chest pain, breathing difficulty, weakness, vision or speech changes occur, seek emergency care. Otherwise repeat after one minute and contact a clinician promptly if still severely high.",15,Color.WHITE,true));}}
  if(!has)c.addView(text("No readings yet",24,Color.WHITE,true));c.addView(text(assessment().reference(),13,0xffe2ecff,false));if(has&&homeOption("trend"))c.addView(new TodayTrend(),new LinearLayout.LayoutParams(-1,dp(76)));action(c,"+ Log blood pressure",()->entry(-1));
  DailyProgress p=dailyProgress();LinearLayout metrics=insightRow(body);LinearLayout one=insightColumn(metrics,1,true),two=insightColumn(metrics,1,false);insightMetric(one,"Monitoring streak",currentMonitoringStreak()+" days","Personal best "+bestMonitoringStreak());insightMetric(two,"Medication logged",p.scheduled==0?"—":p.taken+" / "+p.scheduled,p.scheduled==0?"None scheduled":"Confirmed today");one.setOnClickListener(v->goTo("Streak"));two.setOnClickListener(v->goTo("Routine"));
  if(homeOption("routine"))todayRoutine(body);if(companionEnabled()&&homeOption("pulse"))homePulse();if(homeOption("rings"))dailyHealthRings();
  if(homeOption("weekly")){LinearLayout w=card(body,"Your week in health");InsightData d=new InsightData(LocalDate.now().minusDays(6),LocalDate.now());add(w,d.days+" of 7 days monitored · "+d.total+" readings",15,true);action(w,"View MyWeekly recap",()->goTo("Weekly"));}
  if(homeOption("history")){LinearLayout hcard=card(body,"Recent history");action(hcard,"View / hide records",()->{expandedHistory=!expandedHistory;show();});if(expandedHistory){if(getResources().getConfiguration().screenWidthDp>=600){LinearLayout r=insightRow(body);bpHistory(insightColumn(r,1,true));intakeHistory(insightColumn(r,1,false));}else{bpHistory(body);intakeHistory(body);}}}
 }
 boolean expandedHistory=false;
 class TodayTrend extends View{final InsightData d=new InsightData(LocalDate.now().minusDays(6),LocalDate.now());final Paint p=new Paint(3);TodayTrend(){super(MainActivity.this);setContentDescription("Seven-day daily systolic and diastolic trends");}protected void onDraw(Canvas c){float w=getWidth(),h=getHeight();double lo=60,hi=160;for(int i=0;i<d.n;i++)for(int k=0;k<2;k++){double v=d.value(k,i);if(!Double.isNaN(v)){lo=Math.min(lo,v);hi=Math.max(hi,v);}}for(int k=0;k<2;k++){p.setColor(k==0?Color.WHITE:0xffbfb0ff);p.setStrokeWidth(dp(2));boolean prev=false;float px=0,py=0;for(int i=0;i<d.n;i++){double v=d.value(k,i);if(Double.isNaN(v)){prev=false;continue;}float x=dp(8)+(w-dp(16))*i/6f,y=h-dp(7)-(float)((v-lo)/(hi-lo))*(h-dp(14));if(prev)c.drawLine(px,py,x,y,p);c.drawCircle(x,y,dp(2.5f),p);prev=true;px=x;py=y;}}}}
 void todayRoutine(LinearLayout parent){LinearLayout c=card(parent,"Today's routine");android.content.SharedPreferences pref=getPreferences(MODE_PRIVATE);boolean any=false;for(int i=0;i<2;i++){if(!pref.getBoolean("bpReminder"+i,false))continue;any=true;String time=pref.getString("bpTime"+i,i==0?"07:00":"20:00");int count=0;String start=i==0?"05:00:00":"17:00:00",end=i==0?"11:59:59":"23:59:59";try(Cursor r=q("SELECT COUNT(*) FROM bp WHERE substr(at,1,10)=? AND substr(at,12,8)>=? AND substr(at,12,8)<=?",today(),start,end)){if(r.moveToFirst())count=r.getInt(0);}ringLegend(c,BLUE,i==0?"Morning BP":"Evening BP",time+" · "+(count>0?"Recorded in session":"Scheduled reminder"),()->entry(-1));}try(Cursor r=q("SELECT m.name,m.time,COALESCE(i.status,'pending') FROM med m LEFT JOIN intake i ON i.med=m.id AND i.day=? AND i.scheduled=m.time ORDER BY m.time",today())){while(r.moveToNext()){any=true;ringLegend(c,0xff8b79cc,r.getString(0),r.getString(1)+" · "+r.getString(2),()->goTo("Routine"));}}if(!any)add(c,"No reminders or medication schedules configured.",14,false);action(c,"Manage routine",()->goTo("Routine"));}
 void reminderCenter(){LinearLayout c=card(body,"Reminder centre");add(c,"Today's scheduled activities. Open an item to record it; reminders do not change your prescription.",14,false);todayRoutine(body);reminderControls();}
 int recapMode=7;boolean recapPrevious=false;
 void weekly(){LocalDate end=LocalDate.now().minusDays(recapPrevious?recapMode:0),start=end.minusDays(recapMode-1);InsightData d=new InsightData(start,end),prev=new InsightData(start.minusDays(recapMode),start.minusDays(1));LinearLayout h=card(body,"MyWeekly · Health recap");Button selector=button((recapMode==7?"7 days":recapMode==30?"30 days":"365 days")+" ▾",()->{});h.addView(selector);selector.setOnClickListener(v->{PopupMenu m=new PopupMenu(this,selector);for(int n:new int[]{7,30,365})m.getMenu().add(0,n,n,n+" days");m.setOnMenuItemClickListener(item->{recapMode=item.getItemId();recapPrevious=false;show();return true;});m.show();});add(h,start+" – "+end,14,true);action(h,recapPrevious?"View current period":"View previous period",()->{recapPrevious=!recapPrevious;show();});LinearLayout avg=card(body,"Average blood pressure");avg.setBackground(bg(0xff315fae,20));avg.addView(text(d.average()+(d.total>0?" mmHg":""),32,Color.WHITE,true));if(d.total>0&&prev.total>0)avg.addView(text("SYS change "+signed(d.sumS/d.total-prev.sumS/prev.total)+" mmHg · DIA "+signed(d.sumD/d.total-prev.sumD/prev.total)+" mmHg",14,Color.WHITE,false));int med=0;try(Cursor r=q("SELECT COUNT(*) FROM intake WHERE status='taken' AND day>=? AND day<=?",start.toString(),end.toString())){if(r.moveToFirst())med=r.getInt(0);}LinearLayout r=insightRow(body);insightMetric(insightColumn(r,1,true),"Days monitored",d.days+" / "+d.n,"Recorded days");insightMetric(insightColumn(r,1,false),"Readings",d.total+"","Measurements");r=insightRow(body);insightMetric(insightColumn(r,1,true),"Medication confirmations",med+"","Logged intakes");insightMetric(insightColumn(r,1,false),"Within reference",d.total==0?"—":Math.round(d.met*100f/d.total)+"%","Current target");LinearLayout msg=card(body,"Your recap");add(msg,d.days>0?"You recorded your health on "+d.days+" days. Continue your clinician's recommended routine.":"Your recap will appear as you record your health.",15,false);if(d.severeCount>0)add(msg,d.severeCount+" severely high reading(s). Review individual records and clinical guidance.",15,true);action(msg,"Explore MyInsights",()->goTo("Insights"));add(msg,"Descriptive review only; not a diagnosis. Medication confirmations are not an adherence percentage.",12,false);}
 void recordAchievements(){android.content.SharedPreferences p=getPreferences(MODE_PRIVATE);int mask=p.getInt("achievementMask",0),best=bestMonitoringStreak();int[] thresholds={1,7,30,90,180,365};for(int i=0;i<thresholds.length;i++)if(best>=thresholds[i])mask|=1<<i;p.edit().putInt("achievementMask",mask).apply();}
 void achievements(LinearLayout parent){int total=lifetimeDays(),best=bestMonitoringStreak();android.content.SharedPreferences prefs=getPreferences(MODE_PRIVATE);int earned=prefs.getInt("achievementMask",0);int[] thresholds={1,7,30,90,180,365};String[] titles={"First step","7 day hero","30 day hero","90 day hero","180 day hero","365 day hero"};for(int i=0;i<thresholds.length;i++)if(best>=thresholds[i])earned|=1<<i;prefs.edit().putInt("achievementMask",earned).apply();LinearLayout c=card(parent,"Achievements");add(c,"Personal best: "+best+" days · Lifetime monitoring: "+total+" days",14,true);int weeklyGoal=prefs.getInt("weeklyGoal",7);InsightData week=new InsightData(LocalDate.now().minusDays(6),LocalDate.now());add(c,"Weekly goal: "+week.days+" / "+weeklyGoal+" monitoring days",14,false);ProgressBar bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);bar.setMax(weeklyGoal);bar.setProgress(Math.min(weeklyGoal,week.days));c.addView(bar,new LinearLayout.LayoutParams(-1,dp(10)));for(int i=0;i<titles.length;i+=2){LinearLayout row=insightRow(c);for(int j=i;j<i+2;j++){LinearLayout tile=insightColumn(row,1,j==i);tile.setBackground(bg(PALE,12));tile.setPadding(dp(8),dp(8),dp(8),dp(8));add(tile,((earned&(1<<j))!=0?"★ ":"○ ")+titles[j],14,true);add(tile,(earned&(1<<j))!=0?"Earned permanently":"Monitoring milestone",11,false);}}add(c,"Rewards recognise monitoring, not BP results. Missing a day never revokes earned badges.",12,false);}
 void legacyHome(){LinearLayout c=card(body,"Latest blood pressure");try(Cursor r=q("SELECT * FROM bp ORDER BY at DESC,id DESC LIMIT 1")){if(r.moveToFirst()){c.addView(text(reading(r),38,BLUE,true));int s=r.getInt(2),d=r.getInt(3);add(c,assessment().assess(s,d),19,true);add(c,"Clinical classification: "+category(s,d)+" • "+r.getString(1),14,false);if(!r.isNull(4))add(c,"Pulse "+r.getInt(4)+" bpm",16,false);if(s>180||d>120)add(c,"If chest pain, breathing difficulty, weakness, vision or speech changes occur, seek emergency care. Otherwise repeat after one minute and contact a clinician promptly if still severely high.",14,true);}else add(c,"No readings recorded",15,false);}add(c,assessment().reference(),14,false);action(c,"+ Log reading",()->entry(-1));homePulse();dailyHealthRings();LinearLayout holder=body;if(getResources().getConfiguration().screenWidthDp>=600){LinearLayout row=horizontal();body.addView(row);LinearLayout left=vertical(),right=vertical();LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.rightMargin=dp(6);row.addView(left,lp);row.addView(right,new LinearLayout.LayoutParams(0,-2,1));bpHistory(left);intakeHistory(right);}else{bpHistory(holder);intakeHistory(holder);}}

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
 void entry(long id){LinearLayout l=form();String a="",b="",p="",note="",date=now();if(id>=0)try(Cursor r=q("SELECT * FROM bp WHERE id=?",Long.toString(id))){if(r.moveToFirst()){date=r.getString(1);a=r.getString(2);b=r.getString(3);p=r.isNull(4)?"":r.getString(4);note=r.getString(5);}}LinearLayout inputs=insightRow(l);EditText s=field(insightColumn(inputs,1,true),"Systolic (mmHg)",a,2),d=field(insightColumn(inputs,1,false),"Diastolic (mmHg)",b,2),pulse=field(l,"Pulse (optional)",p,2);for(EditText e:new EditText[]{s,d,pulse}){e.setTextSize(28);e.setSingleLine(true);e.setSelectAllOnFocus(true);}LinearLayout extra=vertical();l.addView(extra);EditText when=field(extra,"Date/time · yyyy-MM-dd HH:mm:ss",date,1),notes=field(extra,"Notes (optional)",note,1);if(id<0){extra.setVisibility(View.GONE);action(l,"Date, time & notes",()->extra.setVisibility(extra.getVisibility()==View.VISIBLE?View.GONE:View.VISIBLE));}ScrollView sv=new ScrollView(this);sv.addView(l);AlertDialog dialog=new TrackedBuilder().setTitle(id<0?"Log blood pressure":"Edit reading").setView(sv).setNegativeButton("Cancel",null).setPositiveButton("Save",null).create();if(id>=0)dialog.setButton(AlertDialog.BUTTON_NEUTRAL,"Delete",(x,y)->new TrackedBuilder().setMessage("Delete this reading?").setNegativeButton("Cancel",null).setPositiveButton("Delete",(z,w)->{db.delete("bp","id=?",new String[]{""+id});show();}).show());dialog.show();dialog.getButton(-1).setOnClickListener(v->{try{int sys=Integer.parseInt(val(s)),dia=Integer.parseInt(val(d));Integer pr=val(pulse).isEmpty()?null:Integer.valueOf(val(pulse));LocalDateTime dt=LocalDateTime.parse(val(when),DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));if(sys<=dia||dia<=0||sys>32767||(pr!=null&&(pr<=0||pr>32767))||dt.isAfter(LocalDateTime.now()))throw new Exception();ContentValues cv=new ContentValues();cv.put("at",val(when));cv.put("sys",sys);cv.put("dia",dia);cv.put("pulse",pr);cv.put("notes",val(notes));if(id<0)db.insertOrThrow("bp",null,cv);else db.update("bp",cv,"id=?",new String[]{""+id});dialog.dismiss();if(id<0){pendingPulse="idle";tab="Home";}show();if(id<0){if(getPreferences(MODE_PRIVATE).getBoolean("haptic",true))getWindow().getDecorView().performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);showReadingFeedback(sys,dia);}}catch(Exception e){toast("Check values and date/time. Systolic must exceed diastolic.");}});}
 void meds(){LinearLayout c=card(body,"MyMeds");action(c,"+ Add medication",()->medForm());try(Cursor r=q("SELECT * FROM med ORDER BY id")){while(r.moveToNext()){long id=r.getLong(0);String name=r.getString(1);LinearLayout m=card(body,name+" · "+r.getString(2));double stock=r.getDouble(4),cap=r.getDouble(5),pct=cap>0?stock/cap*100:0;add(m,"Scheduled "+r.getString(6)+" daily",15,false);add(m,"Remaining: "+stock+" tablets",18,true);if(pct<=25)m.addView(text(pct<=10?"Critical stock — check refill":"Low stock — check refill",14,ORANGE,true));action(m,"Refill / correct stock",()->refill(id));}}}
 void medForm(){LinearLayout l=form();EditText name=field(l,"Medication name","",1),dose=field(l,"Prescribed dosage","",1),qty=field(l,"Tablets per dose","1",8194),stock=field(l,"Tablets in stock","",8194);final int[] hour={8},minute={0};Button t=button("08:00 · Select daily time",()->{});t.setOnClickListener(v->{TimePickerDialog picker=new TimePickerDialog(this,dark?android.R.style.Theme_Material_Dialog_Alert:android.R.style.Theme_Material_Light_Dialog_Alert,(view,h,m)->{hour[0]=h;minute[0]=m;t.setText(String.format(Locale.US,"%02d:%02d",h,m));},hour[0],minute[0],true);track(picker);picker.show();});l.addView(t);AlertDialog d=new TrackedBuilder().setTitle("Add prescribed medication").setView(l).setNegativeButton("Cancel",null).setPositiveButton("Save",null).create();d.show();d.getButton(-1).setOnClickListener(v->{try{double q=Double.parseDouble(val(qty)),s=Double.parseDouble(val(stock));if(val(name).isEmpty()||val(dose).isEmpty()||!Double.isFinite(q)||!Double.isFinite(s)||q<=0||s<0)throw new Exception();ContentValues cv=new ContentValues();cv.put("name",val(name));cv.put("dose",val(dose));cv.put("qty",q);cv.put("stock",s);cv.put("capacity",s);cv.put("time",String.format(Locale.US,"%02d:%02d",hour[0],minute[0]));db.insertOrThrow("med",null,cv);syncReminders();d.dismiss();show();}catch(Exception e){toast("Enter medication, dosage and valid quantities.");}});}
 void refill(long id){LinearLayout l=form();EditText e=field(l,"Actual tablets currently in stock","",8194);AlertDialog d=new TrackedBuilder().setTitle("Update physical stock count").setView(l).setNegativeButton("Cancel",null).setPositiveButton("Save",null).create();d.show();d.getButton(-1).setOnClickListener(v->{try{double n=Double.parseDouble(val(e));if(!Double.isFinite(n)||n<0)throw new Exception();ContentValues cv=new ContentValues();cv.put("stock",n);cv.put("capacity",n);db.update("med",cv,"id=?",new String[]{""+id});d.dismiss();show();}catch(Exception x){toast("Enter a valid count.");}});}
 void routine(){LinearLayout c=card(body,"Log Medication Intake");if(companionEnabled()&&pulseAssets.available()&&!pendingPulse.equals("idle")&&!pendingPulse.equals("wave")){PulseAssets.Player feedback=new PulseAssets.Player(this,pulseAssets,skin(),companionMotion(),false);c.addView(feedback,new LinearLayout.LayoutParams(-1,dp(120)));feedback.play(pendingPulse);pendingPulse="idle";}add(c,today()+" · Confirm only doses already taken.",14,false);try(Cursor r=q("SELECT * FROM med ORDER BY time")){if(r.getCount()==0)add(c,"Add a medication in MyMeds first.",14,false);while(r.moveToNext()){long id=r.getLong(0);String name=r.getString(1),dose=r.getString(2),time=r.getString(6);double qty=r.getDouble(3);String status="pending";try(Cursor a=q("SELECT status FROM intake WHERE med=? AND day=? AND scheduled=?",""+id,today(),time)){if(a.moveToFirst())status=a.getString(0);}LinearLayout m=card(body,name+" · "+dose);add(m,time+" · "+status,16,false);if(status.equals("pending")){action(m,"Taken",()->new TrackedBuilder().setMessage("Confirm you already took this scheduled dose?").setNegativeButton("Cancel",null).setPositiveButton("Confirm",(x,y)->log(id,name,dose,time,qty,"taken")).show());action(m,"Skipped",()->log(id,name,dose,time,qty,"skipped"));}else add(m,"Recorded for today.",13,false);}}reminderControls();}
 void log(long id,String name,String dose,String time,double qty,String status){boolean wasComplete=dailyProgress().routineFraction()>=1f;boolean confirmed=false;db.beginTransaction();try{ContentValues cv=new ContentValues();cv.put("med",id);cv.put("name",name);cv.put("dose",dose);cv.put("qty",status.equals("taken")?qty:0);cv.put("day",today());cv.put("scheduled",time);cv.put("at",now());cv.put("status",status);long n=db.insertWithOnConflict("intake",null,cv,SQLiteDatabase.CONFLICT_IGNORE);if(n!=-1&&status.equals("taken")){db.execSQL("UPDATE med SET stock=MAX(0,stock-?) WHERE id=?",new Object[]{qty,id});confirmed=true;}db.setTransactionSuccessful();}finally{db.endTransaction();}if(confirmed){pendingPulse=!wasComplete&&dailyProgress().routineFraction()>=1f?"victory":"dance";toast(personal("Great job")+"! Your intake has been recorded.");}show();}
 String start(){return LocalDate.now().minusDays(period-1).toString();}
 void periodButtons(LinearLayout c){LinearLayout r=horizontal();for(int n:new int[]{7,14,30,90})r.addView(button(""+n+"d",()->{period=n;show();}),new LinearLayout.LayoutParams(0,-2,1));c.addView(r);}

 LocalDate insightFrom=null,insightTo=null; int insightPeriod=30; long insightOffset=0;
 LocalDate insightEnd(){return insightTo==null?LocalDate.now().minusDays(insightOffset*insightPeriod):insightTo;}
 LocalDate insightStart(){return insightFrom==null?insightEnd().minusDays(insightPeriod-1):insightFrom;}
 void shiftInsight(int direction){LocalDate from=insightStart(),to=insightEnd();long span=java.time.temporal.ChronoUnit.DAYS.between(from,to)+1;if(insightFrom==null){insightOffset=Math.max(0,insightOffset-direction);}else{LocalDate end=to.plusDays(direction*span);if(end.isAfter(LocalDate.now()))end=LocalDate.now();insightTo=end;insightFrom=end.minusDays(span-1);}insightDay="";show();}
 boolean chartSys=true,chartDia=true,chartPulse=false;
 String insightDay=""; int chartMode=0;
 class InsightData {
  final LocalDate from,to;final BPTarget target=assessment();final int n;
  final double[][] sums; final int[] counts,pulseCounts;final boolean[] severe,low;
  final int[] distribution=new int[6]; final List<double[]> individual=new ArrayList<>(); final List<String> timestamps=new ArrayList<>(); final double[][][] sessions; final int[][] sessionCounts,sessionPulseCounts; final boolean[][] sessionSevere,sessionLow;
  int total,met,days,pulses,lowCount,severeCount,minS=Integer.MAX_VALUE,minD=Integer.MAX_VALUE,maxS=0,maxD=0;
  double sumS,sumD,sumP;
  InsightData(LocalDate f,LocalDate t){from=f;to=t;n=(int)java.time.temporal.ChronoUnit.DAYS.between(f,t)+1;sums=new double[3][n];counts=new int[n];pulseCounts=new int[n];severe=new boolean[n];low=new boolean[n];sessions=new double[2][3][n];sessionCounts=new int[2][n];sessionPulseCounts=new int[2][n];sessionSevere=new boolean[2][n];sessionLow=new boolean[2][n];
   try(Cursor r=q("SELECT at,sys,dia,pulse FROM bp WHERE substr(at,1,10)>=? AND substr(at,1,10)<=? ORDER BY at",f.toString(),t.toString())){
    while(r.moveToNext()){int i=(int)java.time.temporal.ChronoUnit.DAYS.between(f,LocalDate.parse(r.getString(0).substring(0,10)));if(i<0||i>=n)continue;int s=r.getInt(1),d=r.getInt(2);String at=r.getString(0);int hour=Integer.parseInt(at.substring(11,13)),session=hour>=5&&hour<12?0:hour>=17&&hour<24?1:-1;double pulse=r.isNull(3)?Double.NaN:r.getInt(3);individual.add(new double[]{s,d,pulse,i+(hour*3600+Integer.parseInt(at.substring(14,16))*60+(at.length()>=19?Integer.parseInt(at.substring(17,19)):0))/86400.0});timestamps.add(at);if(session>=0){sessionCounts[session][i]++;sessions[session][0][i]+=s;sessions[session][1][i]+=d;if(!Double.isNaN(pulse)){sessionPulseCounts[session][i]++;sessions[session][2][i]+=pulse;}sessionSevere[session][i]|=s>180||d>120;sessionLow[session][i]|=s<90||d<60;}if(counts[i]++==0)days++;total++;sumS+=s;sumD+=d;sums[0][i]+=s;sums[1][i]+=d;minS=Math.min(minS,s);maxS=Math.max(maxS,s);minD=Math.min(minD,d);maxD=Math.max(maxD,d);
     if(!r.isNull(3)){int p=r.getInt(3);sumP+=p;pulses++;pulseCounts[i]++;sums[2][i]+=p;}
     if(target.meets(s,d))met++;boolean high=s>180||d>120,l=s<90||d<60;if(high){severe[i]=true;severeCount++;}if(l){low[i]=true;lowCount++;}
     int k=high?4:s>=140||d>=90?3:s>=130||d>=80?2:l?5:s>=120?1:0;distribution[k]++;
    }
   }
  }
  double value(int k,int i){int count=k==2?pulseCounts[i]:counts[i];return count==0?Double.NaN:sums[k][i]/count;}
  double sessionValue(int session,int k,int i){int n=k==2?sessionPulseCounts[session][i]:sessionCounts[session][i];return n==0?Double.NaN:sessions[session][k][i]/n;}
  String average(){return total==0?"—":fmt(sumS/total)+"/"+fmt(sumD/total);}
 }
 String fmt(double v){return String.format(Locale.US,"%.1f",v);}
 String signed(double v){return String.format(Locale.US,"%+.1f",v);}
 void chooseInsightDates(){LocalDate from=insightStart(),to=insightEnd();LinearLayout l=form();EditText f=field(l,"From (yyyy-MM-dd)",from.toString(),1),t=field(l,"To (yyyy-MM-dd)",to.toString(),1);AlertDialog dialog=new TrackedBuilder().setTitle("Custom date range").setView(l).setNegativeButton("Cancel",null).setPositiveButton("Apply",null).create();dialog.show();dialog.getButton(-1).setOnClickListener(v->{try{LocalDate x=LocalDate.parse(val(f)),y=LocalDate.parse(val(t));long span=java.time.temporal.ChronoUnit.DAYS.between(x,y);if(span<0||span>365||y.isAfter(LocalDate.now()))throw new Exception();insightFrom=x;insightTo=y;insightDay="";dialog.dismiss();show();}catch(Exception e){toast("Choose a valid date range of up to 366 days, ending today or earlier.");}});}
 LinearLayout insightRow(LinearLayout parent){LinearLayout r=horizontal();parent.addView(r,new LinearLayout.LayoutParams(-1,-2));return r;}
 LinearLayout insightColumn(LinearLayout r,float weight,boolean gap){LinearLayout l=vertical();LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,weight);if(gap)p.rightMargin=dp(8);r.addView(l,p);return l;}
 void insightMetric(LinearLayout parent,String label,String value,String unit){LinearLayout c=card(parent,"");c.addView(text(label,12,MUTED,false));c.addView(text(value,23,BLUE,true));c.addView(text(unit,12,MUTED,false));}
 void insightRange(LinearLayout parent){
  LinearLayout top=horizontal();top.setGravity(Gravity.CENTER_VERTICAL);TextView label=text("MyInsights",22,INK,true);top.addView(label,new LinearLayout.LayoutParams(0,-2,1));
  Button select=button((insightFrom==null?"Last "+insightPeriod+" days":"Custom range")+"  ▾",()->{});top.addView(select,new LinearLayout.LayoutParams(-2,dp(44)));select.setOnClickListener(v->{PopupMenu menu=new PopupMenu(this,select);for(int days:new int[]{7,14,30,90})menu.getMenu().add(0,days,days,"Last "+days+" days"+(insightFrom==null&&insightPeriod==days?"  ✓":""));menu.getMenu().add(0,999,999,"Custom range");menu.setOnMenuItemClickListener(item->{int id=item.getItemId();if(id==999){chooseInsightDates();return true;}insightPeriod=id;insightOffset=0;insightFrom=null;insightTo=null;insightDay="";show();return true;});menu.show();});parent.addView(top);add(parent,"Understand your health trends",13,false);
  LinearLayout timeline=horizontal();timeline.setGravity(Gravity.CENTER_VERTICAL);timeline.setBackground(bg(PALE,14));timeline.setPadding(dp(4),dp(5),dp(4),dp(5));Button prev=button("‹",()->shiftInsight(-1));prev.setTextSize(25);prev.setContentDescription("Previous reporting period");timeline.addView(prev,new LinearLayout.LayoutParams(dp(44),dp(48)));
  LinearLayout center=vertical();center.setGravity(Gravity.CENTER);LocalDate from=insightStart(),to=insightEnd();DateTimeFormatter date=DateTimeFormatter.ofPattern("d MMM yyyy",Locale.getDefault());TextView dates=text(from.format(date)+" – "+to.format(date),14,INK,true);dates.setGravity(Gravity.CENTER);center.addView(dates);TextView status=text(to.equals(LocalDate.now())?"Current period":"Historical period",12,MUTED,false);status.setGravity(Gravity.CENTER);center.addView(status);timeline.addView(center,new LinearLayout.LayoutParams(0,-2,1));
  Button next=button("›",()->shiftInsight(1));next.setTextSize(25);next.setContentDescription("Next reporting period");next.setEnabled(to.isBefore(LocalDate.now()));next.setAlpha(next.isEnabled()?1f:.35f);timeline.addView(next,new LinearLayout.LayoutParams(dp(44),dp(48)));parent.addView(timeline);
 }
 void insights(){
  LocalDate from=insightStart(),to=insightEnd();
  InsightData d=new InsightData(from,to),previous=new InsightData(from.minusDays(d.n),from.minusDays(1));
  LinearLayout heading=card(body,"");insightRange(heading);
  LinearLayout hero=card(body,"");hero.setBackground(bg(dark?0xff29466c:0xff4276d9,20));int white=Color.WHITE,soft=0xffe2ecff;
  hero.addView(text("Average blood pressure",14,soft,false));hero.addView(text(d.average()+(d.total==0?"":" mmHg"),32,white,true));
  hero.addView(text(d.total==0?"No readings in this period":d.target.assess(d.sumS/d.total,d.sumD/d.total)+" · average",16,white,true));hero.addView(text(d.target.reference(),13,soft,false));hero.addView(text(d.total+" readings • "+d.days+" of "+d.n+" days monitored",12,soft,false));
  boolean wide=getResources().getConfiguration().screenWidthDp>=600;LinearLayout left=body,right=body;if(wide){LinearLayout row=insightRow(body);left=insightColumn(row,1.65f,true);right=insightColumn(row,1,false);}
  LinearLayout trend=card(left,"");chartControls(trend,d,false);action(trend,"Expand chart",()->expandInsight(d));
  LinearLayout ring=card(right,"Target achievement");ring.addView(new InsightRing(d),new LinearLayout.LayoutParams(-1,dp(155)));add(ring,d.total==0?"No readings to assess":d.met+" of "+d.total+" readings meet your reference",15,true);add(ring,d.target.reference(),12,false);add(ring,"Current target applied to this entire period.",12,false);
  LinearLayout metrics=card(left,"Key health metrics");
  LinearLayout r1=insightRow(metrics);insightMetric(insightColumn(r1,1,true),"Average pulse",d.pulses==0?"—":fmt(d.sumP/d.pulses),"bpm · "+d.pulses+" records");insightMetric(insightColumn(r1,1,false),"Readings",Integer.toString(d.total),"records");
  LinearLayout r2=insightRow(metrics);insightMetric(insightColumn(r2,1,true),"Systolic range",d.total==0?"—":d.minS+"–"+d.maxS,"mmHg");insightMetric(insightColumn(r2,1,false),"Diastolic range",d.total==0?"—":d.minD+"–"+d.maxD,"mmHg");
  LinearLayout compare=card(right,"Period comparison");add(compare,"Previous: "+previous.from+" to "+previous.to,12,false);LinearLayout cr=insightRow(compare);LinearLayout p=insightColumn(cr,1,true),now=insightColumn(cr,1,false);add(p,"Previous",12,false);add(p,previous.average(),22,true);add(now,"Current",12,false);now.addView(text(d.average(),22,BLUE,true));add(compare,"mmHg · reading-weighted averages",12,false);
  if(d.total>0&&previous.total>0){add(compare,"SYS "+signed(d.sumS/d.total-previous.sumS/previous.total)+" mmHg",15,true);add(compare,"DIA "+signed(d.sumD/d.total-previous.sumD/previous.total)+" mmHg",15,true);}else add(compare,"Both periods need readings to calculate changes.",13,false);
  LinearLayout dist=card(left,"Clinical reading distribution");String[] labels={"Normal","Elevated","Stage 1","Stage 2","Severely high","Low component"};int[] colors={0xff39966e,0xffd0a143,0xffd88b49,0xffd76464,0xffb63b53,0xff7ea6ee};for(int i=0;i<labels.length;i++){LinearLayout row=insightRow(dist);row.addView(text(labels[i],13,INK,false),new LinearLayout.LayoutParams(0,-2,1));row.addView(text(""+d.distribution[i],13,INK,true));View bar=new InsightBar(d.total==0?0:d.distribution[i]/(float)d.total,colors[i]);dist.addView(bar,new LinearLayout.LayoutParams(-1,dp(9)));}
  add(dist,"Standard clinical categories remain separate from your personal target.",12,false);
  LinearLayout obs=card(right,"Key observations");if(d.total==0)add(obs,"Log a reading to begin exploring your trends.",14,false);else{add(obs,d.met+" of "+d.total+" readings ("+Math.round(100f*d.met/d.total)+"%) meet the current reference.",14,false);add(obs,"Monitoring recorded on "+d.days+" of "+d.n+" days.",14,false);if(d.severeCount>0)add(obs,d.severeCount+" severely high reading(s) recorded. Review individual readings and clinical guidance.",14,true);if(d.lowCount>0)add(obs,d.lowCount+" reading(s) with a low component.",14,true);if(d.total>0&&previous.total>0)add(obs,"Average systolic change: "+signed(d.sumS/d.total-previous.sumS/previous.total)+" mmHg. Average diastolic change: "+signed(d.sumD/d.total-previous.sumD/previous.total)+" mmHg.",14,false);}
  add(obs,"Descriptive statistics, not a diagnosis. Review trends with your clinician.",12,false);
 }
 class InsightBar extends View{final float fraction;final int color;final Paint p=new Paint(3);InsightBar(float f,int c){super(MainActivity.this);fraction=f;color=c;}protected void onDraw(Canvas c){float h=getHeight();p.setColor(PALE);c.drawRoundRect(0,0,getWidth(),h,h/2,h/2,p);if(fraction>0){p.setColor(color);c.drawRoundRect(0,0,getWidth()*fraction,h,h/2,h/2,p);}}}
 class InsightRing extends View{final InsightData data;final Paint p=new Paint(3);InsightRing(InsightData d){super(MainActivity.this);data=d;setContentDescription(d.total==0?"No target data":data.met+" of "+data.total+" readings meet the reference");}protected void onDraw(Canvas c){float cx=getWidth()/2f,cy=getHeight()/2f,r=Math.min(getWidth(),getHeight())*.36f;p.setStrokeWidth(dp(11));p.setStrokeCap(Paint.Cap.ROUND);p.setStyle(Paint.Style.STROKE);p.setColor(PALE);c.drawCircle(cx,cy,r,p);if(data.total>0){p.setColor(BLUE);c.drawArc(cx-r,cy-r,cx+r,cy+r,-90,360f*data.met/data.total,false,p);}p.setStyle(Paint.Style.FILL);p.setTextAlign(Paint.Align.CENTER);p.setTypeface(Typeface.DEFAULT_BOLD);p.setColor(INK);p.setTextSize(dp(29));c.drawText(data.total==0?"—":Math.round(100f*data.met/data.total)+"%",cx,cy+dp(5),p);p.setTypeface(Typeface.DEFAULT);p.setTextSize(dp(11));p.setColor(MUTED);c.drawText("Meeting reference",cx,cy+dp(23),p);}}
 void expandInsight(InsightData d){LinearLayout panel=vertical();panel.setPadding(dp(14),dp(8),dp(14),dp(8));ScrollView sv=new ScrollView(this);sv.addView(panel);chartControls(panel,d,true);AlertDialog dialog=new TrackedBuilder().setTitle("Pressure & pulse trends").setView(sv).setPositiveButton("Done",null).create();dialog.show();if(dialog.getWindow()!=null){dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);dialog.getWindow().setLayout(-1,-2);}}
 void chartControls(LinearLayout parent,InsightData d,boolean expanded){
  LinearLayout modes=insightRow(parent);modes.setGravity(Gravity.CENTER_VERTICAL);TextView chartHeading=text("BP trends",18,INK,true);modes.addView(chartHeading,new LinearLayout.LayoutParams(0,-2,1));String[] modeNames={"Daily avg","Individual","AM / PM"};Button modeSelect=button(modeNames[chartMode]+"  ▾",()->{});modes.addView(modeSelect,new LinearLayout.LayoutParams(-2,dp(44)));modeSelect.setOnClickListener(v->{PopupMenu menu=new PopupMenu(this,modeSelect);for(int i=0;i<modeNames.length;i++)menu.getMenu().add(0,i+1,i,modeNames[i]+(chartMode==i?"  ✓":""));menu.setOnMenuItemClickListener(item->{chartMode=item.getItemId()-1;parent.removeAllViews();chartControls(parent,d,expanded);if(!expanded)action(parent,"Expand chart",()->expandInsight(d));return true;});menu.show();});LinearLayout controls=insightRow(parent);CheckBox s=new CheckBox(this),di=new CheckBox(this),p=new CheckBox(this);CheckBox[] boxes={s,di,p};String[] names={"SYS","DIA","Pulse"};boolean[] values={chartSys,chartDia,chartPulse};for(int i=0;i<3;i++){boxes[i].setText(names[i]);boxes[i].setTextColor(INK);boxes[i].setChecked(values[i]);controls.addView(boxes[i],new LinearLayout.LayoutParams(0,-2,1));}
  TextView detail=text("",15,INK,true);InsightTrend view=new InsightTrend(d,detail);parent.addView(view,new LinearLayout.LayoutParams(-1,dp(expanded?340:260)));parent.addView(detail);add(parent,chartMode==0?"Tap or drag • daily averages • gaps = no data":chartMode==1?"Tap or drag • every measurement at its recorded time":"AM 05:00–11:59 · PM 17:00–23:59 · daily session averages; other times excluded from this view",12,false);if(chartMode==2)add(parent,"Solid = morning · dashed = evening (missing sessions remain gaps)",12,false);add(parent,"Blue SYS · Purple DIA · Teal pulse (bpm, right axis)",12,false);add(parent,"Dashed: "+d.target.reference(),12,false);
  for(int i=0;i<3;i++){final int k=i;boxes[i].setOnCheckedChangeListener((v,on)->{if(k==0)chartSys=on;else if(k==1)chartDia=on;else chartPulse=on;view.updateDetail();view.invalidate();});}view.updateDetail();
 }
 class InsightTrend extends View{
  final InsightData data;final TextView detail;final int mode=chartMode;final Paint p=new Paint(3);int selected=-1;float touchX,touchY;boolean dragging=false;
  InsightTrend(InsightData d,TextView t){super(MainActivity.this);data=d;detail=t;setFocusable(true);setContentDescription("Interactive daily blood pressure and pulse trend");for(int i=d.n-1;i>=0;i--)if(d.counts[i]>0){selected=i;break;}try{LocalDate saved=LocalDate.parse(insightDay);int i=(int)java.time.temporal.ChronoUnit.DAYS.between(d.from,saved);if(i>=0&&i<d.n)selected=i;}catch(Exception ignored){}if(mode==1)selected=d.individual.size()-1;}
  float left(){return dp(31);}float right(){return Math.max(left()+1,getWidth()-dp(chartPulse?39:10));}float top(){return dp(18);}float bottom(){return Math.max(top()+1,getHeight()-dp(34));}
  float x(int i){return left()+(right()-left())*i/Math.max(1,data.n-1);}
  float individualX(int i){return left()+(right()-left())*(float)(data.individual.get(i)[3]/Math.max(1,data.n));}
  float selectedX(){return mode==1?individualX(selected):x(selected);}
  String sessionDetail(int session,int day){int n=data.sessionCounts[session][day];if(n==0)return "No reading";double s=data.sessionValue(session,0,day),d=data.sessionValue(session,1,day),p=data.sessionValue(session,2,day);return fmt(s)+"/"+fmt(d)+" mmHg · "+data.target.assess(s,d)+" · "+n+" reading(s)"+(data.sessionSevere[session][day]?" · Severe reading recorded":"")+(data.sessionLow[session][day]?" · Low component recorded":"")+(chartPulse&&!Double.isNaN(p)?" · "+fmt(p)+" bpm":"");}
  void updateDetail(){if(selected<0){detail.setText("No readings in selected period.");return;}if(mode==1){double[] v=data.individual.get(selected);detail.setText(data.timestamps.get(selected)+"\n"+(int)v[0]+"/"+(int)v[1]+" mmHg · "+data.target.assess(v[0],v[1])+"\nClinical: "+category((int)v[0],(int)v[1])+(chartPulse&&!Double.isNaN(v[2])?" · Pulse "+(int)v[2]+" bpm":""));return;}String date=data.from.plusDays(selected).format(DateTimeFormatter.ofPattern("d MMM yyyy",Locale.getDefault()));if(mode==2){detail.setText(date+"\nMorning: "+sessionDetail(0,selected)+"\nEvening: "+sessionDetail(1,selected));return;}if(data.counts[selected]==0){detail.setText(date+" · No reading");return;}double s=data.value(0,selected),d=data.value(1,selected);String warning=data.severe[selected]?" · Severely high reading recorded":data.low[selected]?" · Low component recorded":"";detail.setText(date+" · "+fmt(s)+"/"+fmt(d)+" mmHg\n"+data.target.assess(s,d)+" (daily average)"+warning+(chartPulse&&!Double.isNaN(data.value(2,selected))?"\nPulse "+fmt(data.value(2,selected))+" bpm":"")+"\n"+data.counts[selected]+" reading(s)");}
  void choose(float x){if(mode==1){if(data.individual.isEmpty())return;int best=0;float distance=Float.MAX_VALUE;for(int i=0;i<data.individual.size();i++){float diff=Math.abs(individualX(i)-x);if(diff<distance){distance=diff;best=i;}}selected=best;updateDetail();invalidate();return;}selected=Math.max(0,Math.min(data.n-1,Math.round((x-left())/(right()-left())*(data.n-1))));insightDay=data.from.plusDays(selected).toString();updateDetail();invalidate();}
  @Override public boolean onTouchEvent(android.view.MotionEvent e){switch(e.getActionMasked()){case MotionEvent.ACTION_DOWN:touchX=e.getX();touchY=e.getY();dragging=false;return true;case MotionEvent.ACTION_MOVE:if(!dragging&&Math.abs(e.getX()-touchX)>dp(7)&&Math.abs(e.getX()-touchX)>Math.abs(e.getY()-touchY)){dragging=true;getParent().requestDisallowInterceptTouchEvent(true);}if(dragging)choose(e.getX());return true;case MotionEvent.ACTION_UP:choose(e.getX());getParent().requestDisallowInterceptTouchEvent(false);performClick();return true;case MotionEvent.ACTION_CANCEL:getParent().requestDisallowInterceptTouchEvent(false);return true;default:return true;}}
  @Override public boolean performClick(){super.performClick();return true;}
  void line(Canvas c,float x1,float y1,float x2,float y2,int color,float width){p.setColor(color);p.setStrokeWidth(width);p.setStyle(Paint.Style.STROKE);c.drawLine(x1,y1,x2,y2,p);p.setStyle(Paint.Style.FILL);}
  void label(Canvas c,String s,float x,float y,int color,Paint.Align align){p.setTextAlign(align);p.setTextSize(dp(10));p.setColor(color);p.setStyle(Paint.Style.FILL);c.drawText(s,x,y,p);}
  @Override protected void onDraw(Canvas c){super.onDraw(c);float l=left(),r=right(),t=top(),b=bottom();double lo=Math.min(60,data.target.dia),hi=Math.max(160,data.target.sys),plo=40,phi=120;for(int i=0;i<data.n;i++){for(int k=0;k<2;k++){double v=data.value(k,i);if(!Double.isNaN(v)){lo=Math.min(lo,v);hi=Math.max(hi,v);}}double v=data.value(2,i);if(!Double.isNaN(v)){plo=Math.min(plo,v);phi=Math.max(phi,v);}}
   if(mode!=0)for(double[] v:data.individual){lo=Math.min(lo,Math.min(v[0],v[1]));hi=Math.max(hi,Math.max(v[0],v[1]));if(!Double.isNaN(v[2])){plo=Math.min(plo,v[2]);phi=Math.max(phi,v[2]);}}lo=Math.max(0,Math.floor(lo/20)*20);hi=Math.ceil(hi/20)*20;plo=Math.max(0,Math.floor(plo/20)*20);phi=Math.ceil(phi/20)*20;int purple=dark?0xffb8a0ff:0xff8b79cc,teal=dark?0xff69d8c7:0xff16877c;
   for(int k=0;k<=5;k++){float y=b-(b-t)*k/5f;line(c,l,y,r,y,PALE,dp(1));label(c,""+Math.round(lo+(hi-lo)*k/5),l-dp(4),y+dp(3),MUTED,Paint.Align.RIGHT);if(chartPulse)label(c,""+Math.round(plo+(phi-plo)*k/5),r+dp(4),y+dp(3),teal,Paint.Align.LEFT);}
   p.setPathEffect(new DashPathEffect(new float[]{dp(5),dp(4)},0));if(chartSys){float y=b-(float)((data.target.sys-lo)/(hi-lo))*(b-t);line(c,l,y,r,y,BLUE,dp(1));}if(chartDia){float y=b-(float)((data.target.dia-lo)/(hi-lo))*(b-t);line(c,l,y,r,y,purple,dp(1));}p.setPathEffect(null);
   if(selected>=0){float x=selectedX();line(c,x,t,x,b,MUTED,dp(1));}
   boolean[] enabled={chartSys,chartDia,chartPulse};int[] colors={BLUE,purple,teal};
   for(int k=0;k<3;k++){if(!enabled[k])continue;double min=k==2?plo:lo,max=k==2?phi:hi;
    if(mode==1){for(int i=0;i<data.individual.size();i++){double v=data.individual.get(i)[k];if(Double.isNaN(v))continue;float x=individualX(i),y=b-(float)((v-min)/(max-min))*(b-t);p.setColor(colors[k]);p.setStyle(Paint.Style.FILL);c.drawCircle(x,y,dp(i==selected?5:2.8f),p);}continue;}
    for(int session=0;session<(mode==2?2:1);session++){boolean prev=false;float px=0,py=0;for(int i=0;i<data.n;i++){double v=mode==2?data.sessionValue(session,k,i):data.value(k,i);if(Double.isNaN(v)){prev=false;continue;}float x=x(i),y=b-(float)((v-min)/(max-min))*(b-t);if(mode==2&&session==1)p.setPathEffect(new DashPathEffect(new float[]{dp(5),dp(4)},0));if(prev)line(c,px,py,x,y,colors[k],dp(2));p.setPathEffect(null);p.setColor(colors[k]);p.setStyle(mode==2&&session==1?Paint.Style.STROKE:Paint.Style.FILL);p.setStrokeWidth(dp(1.5f));c.drawCircle(x,y,dp(i==selected?4:2.5f),p);p.setStyle(Paint.Style.FILL);px=x;py=y;prev=true;}}
   }
   int labels=Math.max(2,Math.min(5,(int)((r-l)/dp(58))));DateTimeFormatter format=DateTimeFormatter.ofPattern("d MMM",Locale.getDefault());for(int j=0;j<labels;j++){int i=Math.round((data.n-1)*j/(float)(labels-1));if(data.n==1&&j>0)break;label(c,data.from.plusDays(i).format(format),x(i),b+dp(19),MUTED,j==0?Paint.Align.LEFT:j==labels-1?Paint.Align.RIGHT:Paint.Align.CENTER);}
  }
 }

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
  achievements(body);LinearLayout calendar=card(body,"Daily Health Timeline");add(calendar,"Last 30 days · Tap a date to animate its emoji.",13,false);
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

 String reportFormat="pdf",reportPatient="";boolean reportBP=true,reportMed=true,reportNotes=true;
 LocalDate reportFrom=null,reportTo=null;int reportDays=30;
 String reportStart(){return reportFrom==null?LocalDate.now().minusDays(reportDays-1).toString():reportFrom.toString();}
 String reportEnd(){return reportTo==null?today():reportTo.toString();}
 ClinicalReports loadReport(){ClinicalReports report=new ClinicalReports(reportStart(),reportEnd(),assessment());report.patient=reportPatient;report.includeBP=reportBP;report.includeMed=reportMed;report.includeNotes=reportNotes;try(Cursor r=q("SELECT * FROM bp WHERE substr(at,1,10)>=? AND substr(at,1,10)<=? ORDER BY at,id",report.from,report.to)){report.readBP(r);}try(Cursor r=q("SELECT day,scheduled,at,name,dose,qty,status FROM intake WHERE day>=? AND day<=? ORDER BY day,scheduled,at",report.from,report.to)){report.readMed(r);}return report;}
 void reportDates(){LinearLayout l=form();EditText f=field(l,"From (yyyy-MM-dd)",reportStart(),1),t=field(l,"To (yyyy-MM-dd)",reportEnd(),1);AlertDialog d=new TrackedBuilder().setTitle("Report period").setView(l).setNegativeButton("Cancel",null).setPositiveButton("Apply",null).create();d.show();d.getButton(-1).setOnClickListener(v->{try{LocalDate x=LocalDate.parse(val(f)),y=LocalDate.parse(val(t));long span=java.time.temporal.ChronoUnit.DAYS.between(x,y);if(span<0||span>365||y.isAfter(LocalDate.now()))throw new Exception();reportFrom=x;reportTo=y;d.dismiss();show();}catch(Exception e){toast("Choose a valid date range up to 366 days.");}});}
 void reportPatientForm(){LinearLayout l=form();EditText name=field(l,"Patient name (optional)",reportPatient,1);name.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(80)});new TrackedBuilder().setTitle("Report identification").setView(l).setNegativeButton("Cancel",null).setPositiveButton("Apply",(d,w)->{reportPatient=val(name).replaceAll("[\\p{Cc}\\p{Cf}]","").trim();show();}).show();}
 void reportToggle(LinearLayout parent,String label,boolean checked,java.util.function.Consumer<Boolean> setter){Switch s=new Switch(this);s.setText(label);s.setTextColor(INK);s.setChecked(checked);parent.addView(s);s.setOnCheckedChangeListener((v,on)->{setter.accept(on);show();});}
 void reports(){
  LinearLayout h=card(body,"");LinearLayout header=horizontal();header.setGravity(Gravity.CENTER_VERTICAL);header.addView(text("MyReports",22,INK,true),new LinearLayout.LayoutParams(0,-2,1));Button select=button((reportFrom==null?"Last "+reportDays+" days":"Custom range")+"  ▾",()->{});header.addView(select,new LinearLayout.LayoutParams(-2,dp(44)));select.setOnClickListener(v->{PopupMenu menu=new PopupMenu(this,select);for(int days:new int[]{7,14,30,90})menu.getMenu().add(0,days,days,"Last "+days+" days"+(reportFrom==null&&reportDays==days?"  ✓":""));menu.getMenu().add(0,999,999,"Custom range"+(reportFrom!=null?"  ✓":""));menu.setOnMenuItemClickListener(item->{int id=item.getItemId();if(id==999){reportDates();return true;}reportDays=id;reportFrom=null;reportTo=null;show();return true;});menu.show();});h.addView(header);add(h,"Clinical Report Studio",13,false);DateTimeFormatter reportDateFormat=DateTimeFormatter.ofPattern("d MMM yyyy",Locale.getDefault());TextView dates=text(LocalDate.parse(reportStart()).format(reportDateFormat)+" – "+LocalDate.parse(reportEnd()).format(reportDateFormat),14,INK,true);dates.setGravity(Gravity.CENTER);dates.setBackground(bg(PALE,14));dates.setPadding(dp(8),dp(10),dp(8),dp(10));h.addView(dates,new LinearLayout.LayoutParams(-1,-2));
  LinearLayout left=body,right=body;if(getResources().getConfiguration().screenWidthDp>=600){LinearLayout columns=insightRow(body);left=insightColumn(columns,1,true);right=insightColumn(columns,1,false);}
  ClinicalReports data=loadReport();LinearLayout summary=card(left,"Report overview");summary.setBackground(bg(dark?0xff29466c:0xff4276d9,20));for(String value:new String[]{"CLINICAL PROFESSIONAL",data.bp.size()+" readings · "+data.days()+" days",data.med.size()+" medication records"})summary.addView(text(value, value.startsWith("CLINICAL")?12:19,Color.WHITE,true));summary.addView(text(assessment().reference(),13,0xffe2ecff,false));
  LinearLayout config=card(left,"Report contents");action(config,reportPatient.isEmpty()?"Add patient name (optional)":"Patient: "+reportPatient,()->reportPatientForm());reportToggle(config,"Blood pressure history",reportBP,on->reportBP=on);reportToggle(config,"Medication history",reportMed,on->reportMed=on);if(reportBP)reportToggle(config,"Reading notes",reportNotes,on->reportNotes=on);add(config,"Optional name appears in PDF and Excel, not raw CSV.",12,false);
  LinearLayout formats=card(right,"Output format");String[] keys={"pdf","xlsx","csv"},labels={"PDF · Clinical Health Report","Excel · Clinical Workbook","CSV · Universal Health Data"},desc={"Branded A4 summary, charts and separate histories.","Formatted summary and filterable data worksheets.","Machine-readable records; no decorative formatting."};for(int i=0;i<3;i++){final String key=keys[i];boolean selected=key.equals(reportFormat);Button pick=button((selected?"✓  ":"")+labels[i],()->{reportFormat=key;show();});pick.setBackground(bg(selected?PALE:SURFACE,12));formats.addView(pick,new LinearLayout.LayoutParams(-1,dp(48)));add(formats,desc[i],12,false);}
  LinearLayout output=card(right,"Review & share");action(output,"Preview clinical PDF",()->previewClinicalReport());Button share=button("Share "+reportFormat.toUpperCase(Locale.US)+" report",()->reviewReport(reportFormat));share.setBackground(bg(BLUE,12));share.setTextColor(dark?0xff101b30:Color.WHITE);output.addView(share,new LinearLayout.LayoutParams(-1,dp(52)));add(output,"Private records · Authentication required to share · Files not password-protected.",12,false);
 }
 void previewClinicalReport(){if(!unlocked)return;if(!reportBP&&!reportMed){toast("Select at least one report section.");return;}File f=null;try{f=File.createTempFile("clinical-preview-",".pdf",getCacheDir());loadReport().pdf(f);try(android.os.ParcelFileDescriptor fd=android.os.ParcelFileDescriptor.open(f,android.os.ParcelFileDescriptor.MODE_READ_ONLY);android.graphics.pdf.PdfRenderer renderer=new android.graphics.pdf.PdfRenderer(fd)){
  LinearLayout content=vertical();ScrollView sv=new ScrollView(this);sv.addView(content);int pages=renderer.getPageCount(),limit=Math.min(pages,3);add(content,"PDF preview · "+pages+" page(s)"+(pages>limit?" · First "+limit+" shown":""),13,true);
  for(int i=0;i<limit;i++)try(android.graphics.pdf.PdfRenderer.Page page=renderer.openPage(i)){int w=Math.min(1000,Math.max(480,getResources().getDisplayMetrics().widthPixels-80)),h=Math.round(w*page.getHeight()/(float)page.getWidth());Bitmap bitmap=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);bitmap.eraseColor(Color.WHITE);page.render(bitmap,null,null,android.graphics.pdf.PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);ImageView im=new ImageView(this);im.setImageBitmap(bitmap);im.setAdjustViewBounds(true);content.addView(im,new LinearLayout.LayoutParams(-1,-2));}
  AlertDialog dialog=new TrackedBuilder().setTitle("Clinical PDF preview").setView(sv).setPositiveButton("Done",null).create();dialog.show();if(dialog.getWindow()!=null)dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
 }}catch(Exception e){toast("Unable to preview report.");}finally{if(f!=null)f.delete();}}
 void reviewReport(String format){if(!reportBP&&!reportMed){toast("Select at least one report section.");return;}new TrackedBuilder().setTitle("Review before sharing").setMessage("Period: "+reportStart()+" to "+reportEnd()+"\nFormat: "+format.toUpperCase(Locale.US)+"\nIncludes selected report sections. The exported file is not encrypted. Share only with your intended recipient.").setNegativeButton("Cancel",null).setPositiveButton("Authenticate & share",(d,w)->authorizeExport(format)).show();}
 void export(String format){if(!unlocked||!Arrays.asList("pdf","xlsx","csv").contains(format))return;File f=null;try{File dir=new File(getCacheDir(),"reports");if(!dir.exists()&&!dir.mkdirs())throw new IOException("Cannot create reports directory");File[] old=dir.listFiles();if(old!=null)for(File item:old)if(item.isFile()&&item.getName().startsWith("My120-")&&System.currentTimeMillis()-item.lastModified()>86400000L)item.delete();String from=reportStart(),to=reportEnd();String name="My120-Clinical-"+from+"-to-"+to+"-"+System.currentTimeMillis()+"."+format;f=new File(dir,name);ClinicalReports report=loadReport();if(format.equals("pdf"))report.pdf(f);else if(format.equals("xlsx"))report.xlsx(f);else report.csv(f);Uri uri=Uri.parse("content://com.my120.nativeapp.reports/"+name);Intent share=new Intent(Intent.ACTION_SEND);share.setType(format.equals("pdf")?"application/pdf":format.equals("xlsx")?"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet":"text/csv");share.putExtra(Intent.EXTRA_STREAM,uri);share.setClipData(ClipData.newRawUri("My120 clinical report",uri));share.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);startActivity(Intent.createChooser(share,"Share My120 Hub report"));}catch(Exception e){if(f!=null)f.delete();toast("Unable to generate or share report.");}}
}
