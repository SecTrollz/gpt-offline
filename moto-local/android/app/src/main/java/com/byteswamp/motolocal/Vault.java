package com.byteswamp.motolocal;
import android.app.*;
import android.content.*;
import android.hardware.biometrics.*;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import org.json.*;
import static java.nio.charset.StandardCharsets.UTF_8;

public final class Vault extends Page {
    private final CancellationSignal signal=new CancellationSignal();
    private final Handler timer=new Handler(Looper.getMainLooper());
    private JSONArray notes;
    private LinearLayout rows;
    private EditText query;
    private boolean unlocked,choosing;
    private Uri target;
    private int operation,shown=30;
    private String expansion="";
    static void save(Page page,String text){
        if(text.isBlank()){page.say("Nothing to save yet.");return;}
        page.open(new Intent(page,Vault.class).putExtra("note",Core.clip(text,Core.MAX_TEXT)));
    }
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);screen("Memory","Locked · authenticate to view notes");
        add(primary("Unlock",this::authenticate));
        authenticate();
    }
    private void authenticate(){
        int auth=BiometricManager.Authenticators.BIOMETRIC_STRONG|BiometricManager.Authenticators.DEVICE_CREDENTIAL;
        if(getSystemService(BiometricManager.class).canAuthenticate(auth)!=BiometricManager.BIOMETRIC_SUCCESS){
            say("Set a device screen lock to use Memory.");return;
        }
        new BiometricPrompt.Builder(this).setAllowedAuthenticators(auth).setTitle("Unlock Moto Local memory")
            .build().authenticate(signal,getMainExecutor(),new BiometricPrompt.AuthenticationCallback(){
                @Override public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult r){
                    if(isDestroyed())return;
                    unlocked=true;timer.postDelayed(Vault.this::finish,80000);showVault();
                }
                @Override public void onAuthenticationError(int code,CharSequence message){say(message.toString());}
            });
    }
    private void showVault(){
        body.removeAllViews();
        say("Encrypted · automatically locks after 80 seconds");
        EditText note=field("Write a note",Core.MAX_TEXT);
        note.setText(getIntent().getStringExtra("note"));getIntent().removeExtra("note");
        add(note);
        add(row(primary("Save note",()->{
            String text=note.getText().toString().trim();
            if(!text.isEmpty())task(()->Memory.edit(this,text,-1,null),data->{note.setText("");render(data);});
        }),btn("Lock now",this::finish)));
        add(row(btn("Backup",()->pick(1)),btn("Restore",()->pick(2)),btn("Retention",this::retention)));
        query=field("Search notes by phrase or words",100);add(query);
        add(row(primary("Search",()->{expansion="";shown=30;if(notes!=null)render(notes);}),
                btn("Related words",this::expand)));
        add(text("Related words sends only your search phrase to a local model. It never sends your notes.",14,MUTED));
        rows=new LinearLayout(this);rows.setOrientation(LinearLayout.VERTICAL);add(rows);
        task(()->Memory.edit(this,"",-1,null),this::render);
        if(target!=null){
            Uri uri=target;target=null;
            if(operation==3){
                task(()->Core.read(getContentResolver().openInputStream(uri),Core.MAX_TEXT),note::setText);
            }else password(uri,operation);
        }
        add(btn("Import plain text from phone or USB",()->pick(3)));
    }
    private void retention(){
        choose("Remove older notes on unlock",new String[]{"Keep until deleted","7 days","30 days","90 days"},i->{
            int days=new int[]{0,7,30,90}[i];
            confirm("Change retention?",days==0?"Keep all remaining notes.":"Notes older than "+days+" days will be permanently deleted now and on future unlocks.",()->{
                Engine.prefs(this).edit().putInt("days",days).apply();
                task(()->Memory.edit(this,"",-1,null),this::render);
            });
        });
    }
    private void expand(){
        String q=query.getText().toString().trim();
        if(q.isEmpty() || notes==null){say("Enter a search phrase first.");return;}
        say("Looking for related terms locally…");
        task(()->Engine.answer(this,"","Give six synonyms or related search terms. Output terms only, without explanation. Phrase: "+q,
                null,s->{},s->{}),terms->{
            if(!unlocked || !q.equals(query.getText().toString().trim()))return;
            expansion=Core.clip(terms,180);shown=30;
            say("Also matching "+expansion);
            render(notes);
        });
    }
    private void render(JSONArray data){
        if(!unlocked)return;
        rows.removeAllViews();notes=data;
        String q=query.getText().toString().trim();
        ArrayList<JSONObject> matches=new ArrayList<>();
        Map<JSONObject,Double> scores=new HashMap<>();
        for(int i=data.length()-1;i>=0;i--){
            JSONObject item=data.optJSONObject(i);
            String text=item.optString("body");
            double score=Core.score(q,text)+(expansion.isEmpty()?0:0.35*Core.score(expansion,text));
            if(score>0){scores.put(item,score);matches.add(item);}
        }
        matches.sort(Comparator.comparingDouble(n->-scores.get(n)));
        put(rows,text(matches.size()+" matches  /  "+data.length()+" stored",14,MUTED));
        for(JSONObject n:matches.subList(0,Math.min(shown,matches.size()))){
            long time=n.optLong("time");String text=n.optString("body");
            put(rows,text(new Date(time).toString(),13,ACCENT));
            TextView value=text(Core.clip(text,550),16,INK);value.setTextIsSelectable(true);put(rows,value);
            put(rows,row(btn("Read",()->value.setText(text)),btn("Ask",()->ask("Use this note as reference:\n"+text+"\n\nQuestion: ")),
                btn("Delete",()->confirm("Delete note?","This cannot be undone.",()->
                    task(()->Memory.edit(this,"",time,null),this::render)))));
        }
        if(matches.size()>shown)put(rows,btn("Show more",()->{shown+=30;render(notes);}));
    }
    private void pick(int op){
        choosing=true;
        Intent i=new Intent(op==1?Intent.ACTION_CREATE_DOCUMENT:Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType(op==3?"text/plain":"application/octet-stream");
        if(op==1)i.putExtra(Intent.EXTRA_TITLE,"moto-memory.bin");
        startActivityForResult(i,op);
    }
    @Override protected void onActivityResult(int req,int result,Intent data){
        super.onActivityResult(req,result,data);choosing=false;
        if(result==RESULT_OK && data!=null){target=data.getData();operation=req;}
        if(!unlocked)authenticate();
        else if(target!=null)showVault();
    }
    private void password(Uri uri,int op){
        EditText pw=field("At least 12 characters",128);pw.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        AlertDialog d=new AlertDialog.Builder(this).setTitle(op==1?"Encrypt backup":"Merge encrypted backup")
            .setView(pw).setPositiveButton("Continue",(dialog,k)->{
                char[] pass=pw.getText().toString().toCharArray();pw.setText("");
                if(pass.length<12){say("Use at least 12 characters.");return;}
                task(()->{
                    if(op==1){
                        byte[] bytes=Crypto.backup(pass,Memory.edit(this,"",-1,null).toString().getBytes(UTF_8));
                        try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")){out.write(bytes);}
                        return Memory.edit(this,"",-1,null);
                    }
                    ByteArrayOutputStream buf=new ByteArrayOutputStream();
                    try(InputStream in=getContentResolver().openInputStream(uri)){Core.copy(in,buf,Memory.LIMIT+44);}
                    JSONArray merge=new JSONArray(new String(Crypto.restore(pass,buf.toByteArray()),UTF_8));
                    return Memory.edit(this,"",-1,merge);
                },n->{render(n);say(op==1?"Encrypted backup saved":"Restore complete");});
            }).setNegativeButton("Cancel",null).create();
        d.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);d.show();
    }
    @Override protected void onStop(){
        super.onStop();timer.removeCallbacksAndMessages(null);
        if(unlocked){unlocked=false;notes=null;body.removeAllViews();if(!choosing)finish();}
    }
    @Override protected void onDestroy(){timer.removeCallbacksAndMessages(null);signal.cancel();super.onDestroy();}
}
