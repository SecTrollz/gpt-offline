package com.byteswamp.motolocal;

import android.content.Intent;
import android.os.*;
import android.speech.*;
import android.speech.tts.TextToSpeech;
import java.util.*;
import java.util.function.Consumer;

final class Voice implements RecognitionListener {
    private final Page page;
    private final Consumer<String> result;
    private SpeechRecognizer input;
    private TextToSpeech tts;
    private boolean ready, repeat, wake;
    private final Handler timer=new Handler(Looper.getMainLooper());
    private long deadline;
    Voice(Page p,Consumer<String> r){page=p; result=r;}
    static Intent intent(){
        return new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE,true);
    }
    void start(int mode){
        stop();
        if(!SpeechRecognizer.isOnDeviceRecognitionAvailable(page)){page.say("Install an on-device speech pack first.");return;}
        repeat=mode!=0;wake=mode==2;
        deadline=SystemClock.elapsedRealtime()+15*60000;
        try {
            input=SpeechRecognizer.createOnDeviceSpeechRecognizer(page);
            input.setRecognitionListener(this);
            listen();
        }catch(RuntimeException e){onError(SpeechRecognizer.ERROR_CLIENT);}
    }
    private void listen(){
        if(input==null)return;
        if(SystemClock.elapsedRealtime()>deadline){stop();page.say("15-minute session ended.");return;}
        try{
            page.say(wake?"Listening for “Hey Local” · tap Stop to end":
                repeat?"Meeting dictation · tap Stop to end":"Listening on device…");
            input.startListening(intent());
        } catch(RuntimeException e){onError(SpeechRecognizer.ERROR_CLIENT);}
    }
    public void onResults(Bundle b){
        if(input==null)return;
        ArrayList<String> list=b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        if(list!=null&&!list.isEmpty()){
            String line=list.get(0);
            if(wake){
                int pos=line.toLowerCase(Locale.ROOT).indexOf("hey local");
                if(pos>=0){
                    line=line.substring(pos+9).trim();wake=false;repeat=false;
                    if(line.isBlank()){timer.postDelayed(this::listen,400);return;}
                    result.accept(line);
                }
            }else result.accept(line);
        }
        if(repeat)timer.postDelayed(this::listen,400);
        else {stop();page.say("Review your words before sending.");}
    }
    public void onError(int e){
        if(repeat && (e==SpeechRecognizer.ERROR_SPEECH_TIMEOUT || e==SpeechRecognizer.ERROR_NO_MATCH)){
            timer.postDelayed(this::listen,850);return;
        }
        stop();page.say("On-device speech stopped ("+e+"). Check the installed language pack.");
    }
    public void onReadyForSpeech(Bundle b){}
    public void onBeginningOfSpeech(){}
    public void onRmsChanged(float value){}
    public void onBufferReceived(byte[] b){}
    public void onEndOfSpeech(){}
    public void onPartialResults(Bundle b){}
    public void onEvent(int i,Bundle b){}
    void speak(String text){
        stop();
        if(text.isBlank()){page.say("Nothing to read yet.");return;}
        if(tts==null){
            tts=new TextToSpeech(page,status->page.ui(()->{
                if(tts==null || !page.hasWindowFocus()) return;
                ready=status==TextToSpeech.SUCCESS;
                if(ready)play(text);else page.say("Speech output unavailable.");
            }));
        }else if(ready)play(text);
    }
    private void play(String text){
        Set<android.speech.tts.Voice> voices=tts.getVoices();
        if(voices!=null) for(android.speech.tts.Voice voice:voices){
            if(!voice.isNetworkConnectionRequired() && voice.getLocale().getLanguage().equals(Locale.getDefault().getLanguage())
                && (voice.getFeatures()==null || !voice.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED))
                && tts.setVoice(voice)==TextToSpeech.SUCCESS) {
                tts.speak(Core.clip(text,TextToSpeech.getMaxSpeechInputLength()),TextToSpeech.QUEUE_FLUSH,null,"local");
                return;
            }
        }
        page.say("Install an offline voice for your language.");
    }
    void stop(){
        timer.removeCallbacksAndMessages(null);repeat=false;
        if(input!=null){input.cancel();input.destroy();input=null;}
        if(tts!=null)tts.stop();
    }
    void release(){stop();if(tts!=null)tts.shutdown();tts=null;}
}
