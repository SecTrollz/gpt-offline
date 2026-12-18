package com.byteswamp.motolocal;

import android.app.KeyguardManager;
import android.content.Intent;
import android.os.Bundle;
import android.service.voice.*;
import android.view.View;
import android.widget.*;

public final class Session extends VoiceInteractionSessionService {
    @Override public VoiceInteractionSession onNewSession(Bundle extras) {
        return new VoiceInteractionSession(this) {
            @Override public View onCreateContentView() {
                LinearLayout panel=new LinearLayout(getContext());
                panel.setOrientation(LinearLayout.VERTICAL);
                panel.setBackgroundColor(Page.BG);
                for(Class<?> dest:new Class<?>[]{MainActivity.class,Studio.class,Tools.class}) {
                    String title=dest==MainActivity.class?"Ask Moto Local":dest==Studio.class?"Scan an image":"Open tools";
                    Button b=new Button(getContext());
                    b.setText(title); b.setAllCaps(false);
                    b.setOnClickListener(v->{
                        if(!getContext().getSystemService(KeyguardManager.class).isDeviceLocked()){
                            startAssistantActivity(new Intent(getContext(),dest));
                        }
                        hide();
                    });
                    panel.addView(b);
                }
                return panel;
            }
        };
    }
}
