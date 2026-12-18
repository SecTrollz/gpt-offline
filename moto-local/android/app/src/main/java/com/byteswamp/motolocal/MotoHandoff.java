package com.byteswamp.motolocal;

import android.content.*;
import android.os.*;
import android.view.WindowManager;
import android.widget.*;
import java.util.List;

/** One explicit handoff at a time. The Motorola key remains OS-controlled. */
public final class MotoHandoff extends Page {
    static void offer(Page page,String text){
        if(text.isBlank()){page.say("Write a draft to bring to Moto AI first.");return;}
        page.open(new Intent(page,MotoHandoff.class).putExtra("review",Core.clip(text,Core.MAX_TEXT)));
    }
    private EditText review;
    private final Handler timer=new Handler(Looper.getMainLooper());
    private boolean visible;
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        screen("Use Moto AI","Review the text before handing it off");
        if(Build.VERSION.SDK_INT>=33)setRecentsScreenshotEnabled(false);
        review=field("Text to share",Core.MAX_TEXT);
        review.setText(getIntent().getStringExtra("review"));getIntent().removeExtra("review");add(review);
        add(text("Motorola’s services may use your account or process data in the cloud. Keep passwords, codes and private information out of this draft.",15,MUTED));
        String[] packages={PhoneAI.MOTO,"com.motorola.aiservices","com.motorola.actioncore"};
        String[] names={"Moto AI","Moto AI Services","Action Core"};
        int count=0;
        for(int i=0;i<packages.length;i++){
            String pkg=packages[i];
            for(String action:List.of(Intent.ACTION_PROCESS_TEXT,Intent.ACTION_SEND)){
                Intent intent=new Intent(action).setPackage(pkg).setType("text/plain");
                if(intent.resolveActivity(getPackageManager())==null)continue;
                count++;
                boolean process=action.equals(Intent.ACTION_PROCESS_TEXT);
                String label=names[i];
                add(primary((process?"Process with ":"Share with ")+label,()->confirm("Send to "+label+"?",
                    "Only the reviewed text will leave Moto Local.",()->{
                        String draft=review.getText().toString();
                        if(process)intent.putExtra(Intent.EXTRA_PROCESS_TEXT,draft).putExtra(Intent.EXTRA_PROCESS_TEXT_READONLY,true);
                        else intent.putExtra(Intent.EXTRA_TEXT,draft);
                        open(intent);
                    })));
            }
        }
        if(count==0)card("This firmware offers no direct text action. If Moto AI supports screen context, show the draft and hold the physical AI key.");
        add(btn("Show draft for the AI key",()->confirm("Allow screen context for this draft?",
            "Only this page will allow screen capture for up to 60 seconds. Other screen readers and recorders could see the draft. Use the Motorola key yourself.",this::showDraft)));
        add(btn("Open Moto AI without sharing",()->open(PhoneAI.launch(this))));
    }
    private void showDraft(){
        String text=review.getText().toString();
        if(text.isBlank())return;
        review.setText("");body.removeAllViews();
        say("Hold the AI key · closes after 60 seconds");
        card(text);
        add(primary("Close draft",this::finish));
        visible=true;
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
        timer.postDelayed(this::finish,60000);
    }
    @Override protected void onStop(){
        if(visible){getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);body.removeAllViews();finish();}
        super.onStop();
    }
    @Override protected void onDestroy(){timer.removeCallbacksAndMessages(null);super.onDestroy();}
}
