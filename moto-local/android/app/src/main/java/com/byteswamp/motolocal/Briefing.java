package com.byteswamp.motolocal;
import android.app.Notification;
import android.service.notification.*;
import java.util.*;

// No posted/removed callbacks or history. Read only when the user chooses
// a source in the foreground. Never read notification intents or actions.
public final class Briefing extends NotificationListenerService {
    private static volatile Briefing connected;
    @Override public void onListenerConnected(){connected=this;}
    @Override public void onListenerDisconnected(){if(connected==this)connected=null;}
    @Override public void onDestroy(){onListenerDisconnected();super.onDestroy();}
    static boolean ready(){return connected!=null;}
    private static StatusBarNotification[] active(){
        Briefing service=connected;
        if(service!=null)try{
            StatusBarNotification[] items=service.getActiveNotifications();
            if(items!=null)return items;
        }catch(SecurityException ignored){}
        return new StatusBarNotification[0];
    }
    static String[] sources(){
        TreeSet<String> packages=new TreeSet<>();
        for(StatusBarNotification s:active())if(s.isClearable())packages.add(s.getPackageName());
        return packages.toArray(new String[0]);
    }
    static String read(String source){
        StringBuilder out=new StringBuilder();
        for(StatusBarNotification s:active()){
            if(!s.isClearable() || !s.getPackageName().equals(source))continue;
            Notification n=s.getNotification();
            if(n.visibility==Notification.VISIBILITY_SECRET || (n.flags&Notification.FLAG_GROUP_SUMMARY)!=0)continue;
            String text=n.extras.getCharSequence(Notification.EXTRA_TITLE,"")+" · "+
                    n.extras.getCharSequence(Notification.EXTRA_TEXT,"");
            if(!Core.sensitive(text) && text.length()>3)out.append(Core.clip(text,400)).append("\n");
            if(out.length()>5000)break;
        }
        return out.toString().trim();
    }
}
