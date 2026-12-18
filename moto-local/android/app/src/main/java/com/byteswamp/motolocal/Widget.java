package com.byteswamp.motolocal;
import android.app.PendingIntent;
import android.appwidget.*;
import android.content.*;
import android.widget.RemoteViews;

public final class Widget extends AppWidgetProvider {
    static PendingIntent ask(Context c){
        return PendingIntent.getActivity(c,0,new Intent(c,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
    }
    @Override public void onUpdate(Context c,AppWidgetManager manager,int[] ids){
        RemoteViews view=new RemoteViews(c.getPackageName(),R.layout.widget);
        view.setOnClickPendingIntent(R.id.ask,ask(c));
        manager.updateAppWidget(ids,view);
    }
}
