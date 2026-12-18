package com.byteswamp.motolocal;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.role.RoleManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Bundle;
import android.provider.Settings;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ImageView;
import android.graphics.Typeface;
import android.widget.ScrollView;
import android.widget.TextView;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.Proxy;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class TermuxActivity extends Activity {
    private static final int BG = Color.rgb(15, 24, 34);
    private static final int PANEL = Color.rgb(29, 43, 57);
    private static final int INK = Color.rgb(232, 241, 245);
    private static final int MUTED = Color.rgb(166, 193, 204);
    private static final int ACCENT = Color.rgb(132, 220, 201);
    private static final String URL = "http://127.0.0.1:18654/v1/task";
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private EditText prompt;
    private TextView transcript, status;
    private ScrollView scroll;
    private LinearLayout controls;
    private String token = "";
    private boolean busy = false;
    private SpeechRecognizer recognizer;
    private final ArrayList<String> turns = new ArrayList<>();

    private int dp(float value) { return (int)(getResources().getDisplayMetrics().density*value+0.5f); }
    private TextView text(String label, float size, int color) {
        TextView t=new TextView(this); t.setText(label); t.setTextSize(size); t.setTextColor(color); return t;
    }
    private Button button(String label, View.OnClickListener action) {
        Button b=new Button(this); b.setText(label); b.setAllCaps(false); b.setTextColor(INK);
        b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(PANEL));
        b.setOnClickListener(action); return b;
    }

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_SECURE,WindowManager.LayoutParams.FLAG_SECURE);
        getWindow().setStatusBarColor(BG); getWindow().setNavigationBarColor(BG);
        LinearLayout root=new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18),dp(18),dp(18),dp(12)); root.setBackgroundColor(BG);
        LinearLayout heading=new LinearLayout(this);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        ImageView mark=new ImageView(this); mark.setImageResource(R.mipmap.ic_launcher);
        mark.setContentDescription(getString(R.string.app_name));
        heading.addView(mark,new LinearLayout.LayoutParams(dp(48),dp(48)));
        TextView title=text(getString(R.string.app_name),26,INK);
        title.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        title.setPadding(dp(12),0,0,0);
        heading.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        heading.addView(button("About",v->about()));
        root.addView(heading);
        status=text("Start gpt-moto serve in Termux, then pair.",13,MUTED);
        status.setPadding(0,dp(4),0,dp(12)); root.addView(status);

        LinearLayout top=new LinearLayout(this);
        top.addView(button("Pair",v->pair()),new LinearLayout.LayoutParams(0,-2,1));
        top.addView(button("Assistant",v->assistant()),new LinearLayout.LayoutParams(0,-2,1));
        top.addView(button("Settings",v->pages()),new LinearLayout.LayoutParams(0,-2,1));
        root.addView(top);

        scroll=new ScrollView(this); scroll.setFillViewport(true);
        transcript=text("Ask a question or describe a device problem.",16,INK);
        transcript.setTextIsSelectable(true);
        transcript.setPadding(dp(12),dp(12),dp(12),dp(12));
        transcript.setBackgroundColor(PANEL);
        scroll.addView(transcript,new ScrollView.LayoutParams(-1,-1));
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));

        prompt=new EditText(this); prompt.setTextColor(INK); prompt.setHintTextColor(MUTED);
        prompt.setHint("Message the local model"); prompt.setMinLines(2); prompt.setMaxLines(5);
        prompt.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        root.addView(prompt,new LinearLayout.LayoutParams(-1,-2));
        controls=new LinearLayout(this); controls.setGravity(Gravity.CENTER_VERTICAL);
        controls.addView(button("Voice",v->voice()),new LinearLayout.LayoutParams(0,-2,1));
        controls.addView(button("Diagnose",v->send(true)),new LinearLayout.LayoutParams(0,-2,1));
        Button send=button("Send",v->send(false));
        send.setTextColor(BG); send.setBackgroundTintList(android.content.res.ColorStateList.valueOf(ACCENT));
        controls.addView(send,new LinearLayout.LayoutParams(0,-2,1));
        root.addView(controls);
        root.addView(button("Repair automatic time",v->repairMenu()));
        root.setOnApplyWindowInsetsListener((view,insets)->{
            android.graphics.Insets bars=insets.getInsets(android.view.WindowInsets.Type.systemBars());
            view.setPadding(dp(18)+bars.left,dp(18)+bars.top,dp(18)+bars.right,dp(12)+bars.bottom);
            return insets;
        });
        setContentView(root);
        if (getIntent()!=null && Intent.ACTION_ASSIST.equals(getIntent().getAction())) prompt.requestFocus();
        // Ignore all extras from external callers: no screen data collection or automatic actions.
    }
    private void about() {
        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.app_name)+" · Termux")
                .setMessage(getString(R.string.copyright_notice)+"\n\nIndependent local AI companion. Chat and device tasks run through the Termux service on this device.")
                .setPositiveButton("Close",null).show();
    }
    private void pair() {
        EditText e=new EditText(this); e.setSingleLine(true);
        e.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        e.setHint("64-character session token");
        new AlertDialog.Builder(this).setTitle("Pair with your Termux service").setView(e)
                .setPositiveButton("Pair",(d,w)->{
                    String candidate=e.getText().toString().trim(); e.setText("");
                    if(!candidate.matches("[a-f0-9]{64}")) { status.setText("Invalid token."); return; }
                    token=candidate; status.setText("Token entered. Send a message to verify.");
                }).setNegativeButton("Cancel",null).show();
    }
    private void assistant() {
        try {
            RoleManager roles=getSystemService(RoleManager.class);
            if(roles!=null && roles.isRoleAvailable(RoleManager.ROLE_ASSISTANT)) {
                if(roles.isRoleHeld(RoleManager.ROLE_ASSISTANT)) {
                    status.setText("Moto Local is selected as the digital assistant."); return;
                }
                startActivityForResult(roles.createRequestRoleIntent(RoleManager.ROLE_ASSISTANT),24);
            } else startActivity(new Intent(Settings.ACTION_SETTINGS));
        } catch(Exception e) { open(Settings.ACTION_SETTINGS); }
    }
    private void open(String action) {
        try { startActivity(new Intent(action)); }
        catch(Exception e) { status.setText("Page unavailable; open Android Settings manually."); }
    }
    private void pages() {
        String[] labels={"Passwords and passkeys","Security","Accounts","Date and time","Wi-Fi","Device information"};
        String[] actions={Settings.ACTION_SETTINGS,Settings.ACTION_SECURITY_SETTINGS,Settings.ACTION_SYNC_SETTINGS,
                Settings.ACTION_DATE_SETTINGS,Settings.ACTION_WIFI_SETTINGS,Settings.ACTION_DEVICE_INFO_SETTINGS};
        new AlertDialog.Builder(this).setTitle("Open Android settings").setItems(labels,(d,w)->{
            open(actions[w]);
            if(w==0) status.setText("Search Settings for passwords, passkeys and autofill.");
        }).show();
    }
    private void append(String who,String value) {
        transcript.append("\n\n"+who+"\n"+value);
        scroll.post(()->scroll.fullScroll(View.FOCUS_DOWN));
    }
    private void send(boolean diagnose) {
        String input=prompt.getText().toString().trim();
        if(input.isEmpty()) return;
        if(input.length()>2000) { status.setText("Message too long; limit is 2,000 characters."); return; }
        if(token.isEmpty()) { pair(); return; }
        if(busy) return;
        prompt.setText(""); append("You",input);
        String context=input;
        if(!diagnose && !turns.isEmpty()) {
            String previous=String.join("\n",turns);
            if(previous.length()>1400) previous=previous.substring(previous.length()-1400);
            context=previous+"\nUser: "+input;
        }
        final String original=input;
        request(diagnose?"diagnose":"chat",context,null,(answer,confirmation)->{
            append(diagnose?"Device evidence":"Local model",answer);
            if(!diagnose) {
                turns.add("User: "+original+"\nAssistant: "+answer);
                while(turns.size()>4) turns.remove(0);
            }
        });
    }
    private void repairMenu() {
        if(token.isEmpty()) { pair(); return; }
        String[] labels={"Enable automatic date/time","Enable automatic time zone"};
        String[] ops={"automatic-time","automatic-time-zone"};
        new AlertDialog.Builder(this).setTitle("Select a supported repair").setItems(labels,(d,w)->{
            String op=ops[w];
            request("repair-preview",op,null,(answer,confirmation)->{
                new AlertDialog.Builder(this).setTitle("Review exact change").setMessage(answer)
                        .setPositiveButton("Apply",(dlg,which)->request("repair-apply",op,confirmation,
                                (result,unused)->append("Repair result",result)))
                        .setNegativeButton("Cancel",null).show();
            });
        }).show();
    }
    private interface Done { void result(String answer,String confirmation); }
    private void request(String action,String value,String confirmation,Done done) {
        if(busy) { status.setText("A task is already running."); return; }
        busy=true; status.setText("Working locally...");
        final String session=token;
        executor.execute(()->{
            HttpURLConnection c=null;
            try {
                JSONObject body=new JSONObject().put("action",action).put("text",value);
                if(confirmation!=null) body.put("confirmation",confirmation);
                byte[] bytes=body.toString().getBytes(StandardCharsets.UTF_8);
                c=(HttpURLConnection)new URL(URL).openConnection(Proxy.NO_PROXY);
                c.setInstanceFollowRedirects(false);
                c.setConnectTimeout(4000); c.setReadTimeout(450000);
                c.setRequestMethod("POST"); c.setDoOutput(true);
                c.setRequestProperty("Authorization","Bearer "+session);
                c.setRequestProperty("Content-Type","application/json");
                c.setFixedLengthStreamingMode(bytes.length);
                try (java.io.OutputStream out=c.getOutputStream()) {out.write(bytes);}
                int code=c.getResponseCode();
                InputStream source=code==200?c.getInputStream():c.getErrorStream();
                if(source==null) throw new IllegalStateException("Local service returned "+code);
                ByteArrayOutputStream buffer=new ByteArrayOutputStream();
                try(InputStream in=source) {
                    byte[] block=new byte[8192]; int n;
                    while((n=in.read(block))!=-1){
                        if(buffer.size()+n>1000000) throw new IllegalStateException("Response exceeded safety limit.");
                        buffer.write(block,0,n);
                    }
                }
                JSONObject result=new JSONObject(buffer.toString("UTF-8"));
                if(code!=200) throw new IllegalStateException(result.optString("error","Request failed."));
                String answer=result.getString("answer");
                String confirm=result.optString("confirmation",null);
                runOnUiThread(()->{if(isDestroyed())return; busy=false; status.setText("Local response received");done.result(answer,confirm);});
            } catch(Exception e) {
                String message=e.getMessage()==null?"Connection failed":e.getMessage();
                runOnUiThread(()->{if(isDestroyed())return; busy=false; status.setText("Local service error");append("Error",message);});
            } finally {if(c!=null)c.disconnect();}
        });
    }
    private void voice() {
        if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},42); return;
        }
        if(!SpeechRecognizer.isOnDeviceRecognitionAvailable(this)) {
            status.setText("On-device speech unavailable; type your message."); return;
        }
        try {
            if(recognizer!=null) recognizer.destroy();
            recognizer=SpeechRecognizer.createOnDeviceSpeechRecognizer(this);
            recognizer.setRecognitionListener(new RecognitionListener() {
                public void onReadyForSpeech(Bundle b){status.setText("Listening locally...");}
                public void onBeginningOfSpeech(){}
                public void onRmsChanged(float v){}
                public void onBufferReceived(byte[] b){}
                public void onEndOfSpeech(){status.setText("Processing speech...");}
                public void onError(int e){status.setText("Offline speech failed; type your message.");}
                public void onResults(Bundle b){
                    ArrayList<String> values=b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    if(values!=null&&!values.isEmpty())prompt.setText(values.get(0));
                    status.setText("Review your message, then send.");
                }
                public void onPartialResults(Bundle b){}
                public void onEvent(int event,Bundle b){}
            });
            Intent intent=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            intent.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE,true);
            recognizer.startListening(intent);
        } catch(Exception e) {status.setText("Offline speech unavailable.");}
    }
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] grants){
        super.onRequestPermissionsResult(request,permissions,grants);
        if(request==42&&grants.length>0&&grants[0]==PackageManager.PERMISSION_GRANTED)voice();
    }
    @Override protected void onDestroy(){
        token=""; if(recognizer!=null)recognizer.destroy(); executor.shutdownNow(); super.onDestroy();
    }
}
