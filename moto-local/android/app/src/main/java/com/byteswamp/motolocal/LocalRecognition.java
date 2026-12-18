package com.byteswamp.motolocal;
import android.content.Intent;
import android.os.*;
import android.speech.*;

// Keep the OS-selected on-device recognizer, even when selected as assistant.
public final class LocalRecognition extends RecognitionService {
    private SpeechRecognizer recognizer;
    private void clear(){
        if(recognizer!=null){recognizer.destroy();recognizer=null;}
    }
    @Override protected void onStartListening(Intent request,Callback cb){
        clear();
        try {
            recognizer=SpeechRecognizer.createOnDeviceSpeechRecognizer(this);
            recognizer.setRecognitionListener(new RecognitionListener(){
                public void onReadyForSpeech(Bundle b){try{cb.readyForSpeech(b);}catch(RemoteException ignored){}}
                public void onBeginningOfSpeech(){try{cb.beginningOfSpeech();}catch(RemoteException ignored){}}
                public void onEndOfSpeech(){try{cb.endOfSpeech();}catch(RemoteException ignored){}}
                public void onRmsChanged(float v){}
                public void onBufferReceived(byte[] b){}
                public void onPartialResults(Bundle b){}
                public void onEvent(int i,Bundle b){}
                public void onError(int e){try{cb.error(e);}catch(RemoteException ignored){} clear();}
                public void onResults(Bundle b){try{cb.results(b);}catch(RemoteException ignored){} clear();}
            });
            recognizer.startListening(Voice.intent());
        } catch(Exception ex){
            clear();
            try{cb.error(SpeechRecognizer.ERROR_CLIENT);}catch(RemoteException ignored){}
        }
    }
    @Override protected void onStopListening(Callback cb){if(recognizer!=null)recognizer.stopListening();}
    @Override protected void onCancel(Callback cb){clear();}
    @Override public void onDestroy(){clear();super.onDestroy();}
}
