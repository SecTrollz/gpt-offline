package com.byteswamp.motolocal;
import android.service.quicksettings.TileService;
import android.os.Build;
import android.content.Intent;

public final class QuickTile extends TileService {
    // The PendingIntent overload does not exist until API 34.
    @android.annotation.SuppressLint("StartActivityAndCollapseDeprecated")
    @Override public void onClick(){
        super.onClick();
        unlockAndRun(()->{
            if(Build.VERSION.SDK_INT>=34) startActivityAndCollapse(Widget.ask(this));
            else startActivityAndCollapse(new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        });
    }
}
