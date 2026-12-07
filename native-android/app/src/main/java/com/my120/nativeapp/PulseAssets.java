package com.my120.nativeapp;

import android.content.Context;
import android.graphics.*;
import android.net.Uri;
import android.os.SystemClock;
import android.util.LruCache;
import android.view.*;
import java.io.*;
import java.util.*;
import java.util.zip.*;

final class PulseAssets {
 static final String[] ACTIONS={"idle","wave","flight","dance","power","thumb","victory"};
 static final String[] SKINS={"Serenity Base","Silver Guardian","Golden Guardian","Midnight Pulse","Diamond Pulse","Legendary Pulse"};
 static final String[] POWERS={"Heart Wave","Guardian Shield","Solar Burst","Cosmic Portal","Crystal Storm","Ascension"};
 static final int[] MILESTONES={0,7,30,90,180,365};
 static final int[] ENERGY={0xff4276d9,0xffc6d5e7,0xffffcd5b,0xffac7bff,0xff78e5fa,0xffdda2ff};
 static int frames(String a){return a.equals("wave")?16:12;}
 static final int PREMIUM_CELL=512;
 static int frameMs(String a){return a.equals("wave")?110:a.equals("victory")?150:100;}
 final Context context;
 final File directory;
 final LruCache<String,Bitmap> cache=new LruCache<String,Bitmap>(48*1024*1024){@Override protected int sizeOf(String k,Bitmap b){return b.getByteCount();}};
 PulseAssets(Context c){context=c;directory=new File(c.getFilesDir(),"pulse-assets");}
 boolean bundled(){try{Set<String> names=new HashSet<>(Arrays.asList(context.getAssets().list("pulse")));for(String action:ACTIONS)if(!names.contains(action+".webp"))return false;return true;}catch(Exception e){return false;}}
 boolean available(){if(bundled())return true;for(String action:ACTIONS){if(!new File(directory,action+".webp").isFile())return false;}return true;}
 Bitmap sheet(String action){
  if(!Arrays.asList(ACTIONS).contains(action))return null;
  Bitmap b=cache.get(action);if(b!=null)return b;
  File f=new File(directory,action+".webp");
  if(bundled()){try(InputStream in=context.getAssets().open("pulse/"+action+".webp")){b=BitmapFactory.decodeStream(in);}catch(IOException e){return null;}}else if(f.isFile()){b=BitmapFactory.decodeFile(f.getAbsolutePath());}else return null;if(b!=null&&(b.getWidth()==1024||b.getWidth()==2048)&&b.getHeight()==(frames(action)+3)/4*(b.getWidth()/4)){cache.put(action,b);return b;}return null;
 }
 static void remove(File f){File[] fs=f.listFiles();if(fs!=null)for(File child:fs)remove(child);f.delete();}
 void importPack(Uri uri)throws IOException{
  File stage=new File(context.getFilesDir(),"pulse-import-stage"), backup=new File(context.getFilesDir(),"pulse-assets-backup");
  remove(stage);if(!stage.mkdir())throw new IOException("Cannot prepare import");
  Set<String> expected=new HashSet<>();for(String a:ACTIONS)expected.add(a+".webp");Set<String> seen=new HashSet<>();long total=0;
  try{
   try(InputStream raw=context.getContentResolver().openInputStream(uri)){
    if(raw==null)throw new IOException("Cannot open file");
    try(ZipInputStream zip=new ZipInputStream(new BufferedInputStream(raw))){
     byte[] buf=new byte[8192];ZipEntry e;int entries=0;
     while((e=zip.getNextEntry())!=null){
      String n=e.getName();if(++entries>8||e.isDirectory()||(!expected.contains(n)&&!n.equals("manifest.json"))||!seen.add(n))throw new IOException("Unexpected archive entry");
      long length=0;try(OutputStream out=new FileOutputStream(new File(stage,n))){int read;while((read=zip.read(buf))!=-1){length+=read;total+=read;if(length>3*1024*1024||total>12*1024*1024||(n.equals("manifest.json")&&length>8192))throw new IOException("Asset too large");out.write(buf,0,read);}}
      zip.closeEntry();
      if(expected.contains(n)){BitmapFactory.Options opt=new BitmapFactory.Options();opt.inJustDecodeBounds=true;BitmapFactory.decodeFile(new File(stage,n).getAbsolutePath(),opt);String action=n.substring(0,n.length()-5);if(opt.outWidth!=1024||opt.outHeight!=(frames(action)+3)/4*256||!"image/webp".equals(opt.outMimeType))throw new IOException("Invalid image dimensions");}
     }
    }
   }
   if(!seen.containsAll(expected))throw new IOException("Incomplete animation pack");
   remove(backup);if(directory.exists()&&!directory.renameTo(backup))throw new IOException("Cannot replace existing pack");
   if(!stage.renameTo(directory)){backup.renameTo(directory);throw new IOException("Cannot install pack");}
   cache.evictAll();remove(backup);
  }finally{remove(stage);}
 }
 static ColorFilter filter(int skin){
  float[][] matrices={
   null,
   {.55f,.30f,.15f,0,14,.55f,.30f,.15f,0,23,.50f,.30f,.20f,0,37,0,0,0,1,0},
   {.25f,.30f,.70f,0,16,.15f,.45f,.40f,0,4,.12f,.18f,.28f,0,0,0,0,0,1,0},
   {.42f,.12f,.25f,0,0,.06f,.32f,.18f,0,0,.25f,.18f,.75f,0,10,0,0,0,1,0},
   {.60f,.18f,.20f,0,18,.10f,.65f,.25f,0,16,.12f,.20f,.75f,0,18,0,0,0,1,0},
   {.65f,.12f,.35f,0,12,.13f,.45f,.20f,0,3,.20f,.20f,.70f,0,20,0,0,0,1,0}
  };return skin>0&&skin<matrices.length?new ColorMatrixColorFilter(matrices[skin]):null;
 }
 void draw(Canvas c,Paint p,String action,int frame,RectF bounds,int skin,int alpha){
  Bitmap b=sheet(action);if(b==null)return;
  int i=Math.max(0,Math.min(frames(action)-1,frame)),cell=b.getWidth()/4;Rect src=new Rect(i%4*cell,i/4*cell,(i%4+1)*cell,(i/4+1)*cell);
  p.setAlpha(alpha);p.setColorFilter(filter(skin));c.drawBitmap(b,src,bounds,p);p.setColorFilter(null);p.setAlpha(255);
 }
 static class Player extends View{
  final PulseAssets assets;final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
  final boolean motion;final int skin;final GestureDetector gesture;
  String action="idle";long began=SystemClock.uptimeMillis();boolean interactive;
  Player(Context c,PulseAssets a,int skin,boolean motion,boolean interactive){
   super(c);assets=a;this.skin=skin;this.motion=motion;this.interactive=interactive;
   setContentDescription("Pulse, your health companion. Tap for a thumbs-up, double-tap to dance, swipe to fly, or hold for heart power.");
   setFocusable(interactive);setClickable(interactive);
   gesture=new GestureDetector(c,new GestureDetector.SimpleOnGestureListener(){
    @Override public boolean onDown(android.view.MotionEvent e){return true;}
    @Override public boolean onSingleTapConfirmed(android.view.MotionEvent e){performClick();return true;}
    @Override public boolean onDoubleTap(android.view.MotionEvent e){play("dance");return true;}
    @Override public void onLongPress(android.view.MotionEvent e){play("power");}
    @Override public boolean onFling(android.view.MotionEvent a,android.view.MotionEvent b,float vx,float vy){if(a!=null&&b!=null&&Math.abs(b.getY()-a.getY())+Math.abs(b.getX()-a.getX())>30){play("flight");return true;}return false;}
   });
  }
  void play(String next){action=next;began=SystemClock.uptimeMillis();invalidate();}
  @Override public boolean onTouchEvent(android.view.MotionEvent event){return interactive&&gesture.onTouchEvent(event);}
  @Override public boolean performClick(){super.performClick();if(interactive)play("thumb");return true;}
  @Override protected void onDraw(Canvas c){
   super.onDraw(c);long elapsed=SystemClock.uptimeMillis()-began;
   if(!action.equals("idle")&&elapsed>=frames(action)*frameMs(action)){action="idle";began=SystemClock.uptimeMillis();elapsed=0;}
   int frame=motion?(int)(elapsed/frameMs(action)%frames(action)):0;
   float size=Math.min(getWidth(),getHeight())*.94f,cx=getWidth()/2f,cy=getHeight()/2f;RectF bounds=new RectF(cx-size/2,cy-size/2,cx+size/2,cy+size/2);
   assets.draw(c,paint,action,frame,bounds,skin,255);
   if(skin>0){paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(Math.max(1,size*.008f));paint.setColor(ENERGY[skin]);paint.setAlpha(130);float r=size*(.37f+skin*.008f);if(skin==1)c.drawCircle(cx,cy,r,paint);else if(skin==2){for(int j=0;j<12;j++){double a=j*Math.PI/6;c.drawLine(cx+(float)Math.cos(a)*r,cy+(float)Math.sin(a)*r,cx+(float)Math.cos(a)*(r+size*.045f),cy+(float)Math.sin(a)*(r+size*.045f),paint);}}else if(skin==3){c.drawOval(cx-r,cy-r*.8f,cx+r,cy+r*.8f,paint);c.drawOval(cx-r*.8f,cy-r,cx+r*.8f,cy+r,paint);}else if(skin==4){Path diamond=new Path();diamond.moveTo(cx,cy-r);diamond.lineTo(cx+r,cy);diamond.lineTo(cx,cy+r);diamond.lineTo(cx-r,cy);diamond.close();c.drawPath(diamond,paint);}else{c.drawCircle(cx,cy,r,paint);c.drawCircle(cx,cy,r+size*.045f,paint);}paint.setStyle(Paint.Style.FILL);paint.setAlpha(255);}
   if(motion&&action.equals("power")){float t=Math.min(1f,elapsed/(float)(frames(action)*frameMs(action)));paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(Math.max(1,size*.013f));paint.setColor(ENERGY[skin]);paint.setAlpha((int)(180*(1-t)));float r=size*(.12f+t*.43f);if(skin==0)c.drawCircle(cx,cy,r,paint);else if(skin==1){Path shield=new Path();shield.moveTo(cx,cy-r);shield.lineTo(cx+r*.8f,cy-r*.5f);shield.lineTo(cx+r*.65f,cy+r*.4f);shield.lineTo(cx,cy+r);shield.lineTo(cx-r*.65f,cy+r*.4f);shield.lineTo(cx-r*.8f,cy-r*.5f);shield.close();c.drawPath(shield,paint);}else if(skin==2){for(int j=0;j<16;j++){double a=j*Math.PI/8+t;c.drawLine(cx+(float)Math.cos(a)*r*.35f,cy+(float)Math.sin(a)*r*.35f,cx+(float)Math.cos(a)*r,cy+(float)Math.sin(a)*r,paint);}}else if(skin==3){c.save();c.rotate(t*170,cx,cy);c.drawOval(cx-r,cy-r*.5f,cx+r,cy+r*.5f,paint);c.rotate(90,cx,cy);c.drawOval(cx-r,cy-r*.5f,cx+r,cy+r*.5f,paint);c.restore();}else if(skin==4){for(int j=0;j<8;j++){double a=j*Math.PI/4;float x=cx+(float)Math.cos(a)*r,y=cy+(float)Math.sin(a)*r,k=size*.035f;Path crystal=new Path();crystal.moveTo(x,y-k);crystal.lineTo(x+k*.6f,y);crystal.lineTo(x,y+k);crystal.lineTo(x-k*.6f,y);crystal.close();c.drawPath(crystal,paint);}}else{for(int j=0;j<3;j++)c.drawCircle(cx,cy,r*(.65f+j*.23f),paint);}paint.setStyle(Paint.Style.FILL);paint.setAlpha(255);}
   if(motion&&isShown()&&getWindowVisibility()==View.VISIBLE)postInvalidateOnAnimation();
  }
  @Override protected void onWindowVisibilityChanged(int v){super.onWindowVisibilityChanged(v);if(v==View.VISIBLE)invalidate();}
  @Override protected void onAttachedToWindow(){super.onAttachedToWindow();invalidate();}
 }
}
