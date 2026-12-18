package com.byteswamp.motolocal;

import android.service.voice.VoiceInteractionService;
import android.app.assist.AssistStructure;

public final class Assistant extends VoiceInteractionService {
    @Override public void onReady() {
        super.onReady();
        // The assistant never requests a screenshot or view hierarchy.
        setDisabledShowContext(android.service.voice.VoiceInteractionSession.SHOW_WITH_ASSIST |
                android.service.voice.VoiceInteractionSession.SHOW_WITH_SCREENSHOT);
    }
}
