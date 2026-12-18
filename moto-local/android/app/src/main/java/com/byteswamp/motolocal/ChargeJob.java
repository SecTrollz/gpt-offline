package com.byteswamp.motolocal;
import android.app.job.*;
import android.content.*;
import java.util.Date;

public final class ChargeJob extends JobService {
    static final int ID=2407;
    static boolean enabled(Context c){return c.getSystemService(JobScheduler.class).getPendingJob(ID)!=null;}
    static void toggle(Context c){
        JobScheduler scheduler=c.getSystemService(JobScheduler.class);
        if(enabled(c)){
            scheduler.cancel(ID);
            Engine.prefs(c).edit().remove("charge").apply();
        }else scheduler.schedule(new JobInfo.Builder(ID,new ComponentName(c,ChargeJob.class))
                .setRequiresCharging(true).setRequiresBatteryNotLow(true).setPeriodic(3600000).build());
    }
    @Override public boolean onStartJob(JobParameters p){
        String[] lines=Engine.prefs(this).getString("charge","").split("\n");
        StringBuilder b=new StringBuilder(new Date()+" · "+Device.power(this).replace('\n',' '));
        for(int i=0;i<Math.min(lines.length,11);i++)if(!lines[i].isEmpty()) b.append("\n").append(lines[i]);
        Engine.prefs(this).edit().putString("charge",b.toString()).apply();
        return false;
    }
    @Override public boolean onStopJob(JobParameters p){return false;}
}
