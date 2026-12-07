package com.my120.nativeapp;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;

public class QuickWidget extends AppWidgetProvider {
 @Override public void onUpdate(Context context,AppWidgetManager manager,int[] ids){
  for(int id:ids){
   RemoteViews views=new RemoteViews(context.getPackageName(),R.layout.quick_widget);
   Intent bp=new Intent(context,MainActivity.class).setAction("com.my120.OPEN_BP").putExtra("reminderTab","BP").addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
   Intent routine=new Intent(context,MainActivity.class).setAction("com.my120.OPEN_ROUTINE").putExtra("reminderTab","Routine").addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
   views.setOnClickPendingIntent(R.id.widget_bp,PendingIntent.getActivity(context,101,bp,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT));
   views.setOnClickPendingIntent(R.id.widget_routine,PendingIntent.getActivity(context,102,routine,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT));
   manager.updateAppWidget(id,views);
  }
 }
}