package com.byteswamp.motolocal;
import android.Manifest;
import android.app.*;
import android.app.role.RoleManager;
import android.content.*;
import android.content.pm.PackageManager;
import android.location.*;
import android.nfc.*;
import android.os.*;
import android.provider.Settings;
import android.widget.*;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

public final class Tools extends Page {
    private CancellationSignal gps;
    private NfcAdapter nfc;
    private TextView brief;
    private String notes="";
    private static final String[] ROUTINES={"Chat","Scan","Memory","Hardware","Voice and audio settings","Moto AI"};
    private static final String[] TAGS={"chat","scan","memory","hardware","audio","moto"};
    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);screen("Tools","Choose what to access · no background listening");
        section("QUICK START");
        add(row(btn("Hardware",()->go(Hardware.class)),btn("Engines",()->go(Models.class))));
        add(row(btn("Moto AI",()->open(PhoneAI.launch(this))),btn("Assistant setup",this::assistant)));
        add(text("Keep Motorola’s key intact. For Moto Local, choose Quick Launch in Gestures or add its tile or widget. Your firmware controls button and headset routing.",14,MUTED));
        section("BRIEFING");
        brief=card("Choose one app to summarize its current notifications. The Android access grant covers all notifications. Moto Local reads on request only.");
        add(row(btn("Access settings",()->open(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))),btn("Catch up",this::briefing)));
        add(btn("Review for local AI summary",()->{if(!notes.isEmpty())ask("Summarize these notifications. List urgent items first.\n"+notes);}));
        section("PLACES & ROUTINES");
        add(row(btn("Remember location",this::location),btn("Read NFC tag",this::tag)));
        add(text("Read an NDEF text tag like moto:scan. Available actions are "+String.join(", ",TAGS)+". Actions require confirmation.",14,MUTED));
        add(row(btn("Set shortcut",()->choose("Shortcut action",ROUTINES,i->{
            Engine.prefs(this).edit().putInt("shortcut",i).apply();say("Shortcut set to "+ROUTINES[i]);
        })),btn("Run shortcut",()->run(Engine.prefs(this).getInt("shortcut",0)))));
        add(btn("Set a reminder in Calendar",()->open(new Intent(Intent.ACTION_INSERT)
                .setData(android.provider.CalendarContract.Events.CONTENT_URI))));
        section("DEVICE CONTROLS");
        add(row(btn("Audio / Bluetooth",()->open(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS))),
                btn("Volume",()->open(new Intent(Settings.Panel.ACTION_VOLUME)))));
        add(row(btn("Network",()->open(new Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY))),
                btn("Security",()->open(new Intent(Settings.ACTION_SECURITY_SETTINGS)))));
        add(row(btn("Date & time",()->open(new Intent(Settings.ACTION_DATE_SETTINGS))),
                btn("Apps",()->open(new Intent(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS)))));
        add(btn("Diagnose from device readings",()->ask("Explain these Android readings. Suggest safe next steps and say what cannot be inferred.\n"+
            Device.summary(this)+"\n"+Device.routes(this))));
    }
    private void assistant(){
        RoleManager r=getSystemService(RoleManager.class);
        if(!r.isRoleAvailable(RoleManager.ROLE_ASSISTANT)||r.isRoleHeld(RoleManager.ROLE_ASSISTANT))
            open(new Intent(Settings.ACTION_VOICE_INPUT_SETTINGS));
        else confirm("Choose digital assistant?","Android will ask whether to replace your current digital assistant. The dedicated AI key is separate.",
            ()->open(r.createRequestRoleIntent(RoleManager.ROLE_ASSISTANT)));
    }
    private void briefing(){
        if(getSystemService(KeyguardManager.class).isDeviceLocked())return;
        if(!Briefing.ready()){say("Enable notification access first.");return;}
        String[] packages=Briefing.sources();
        if(packages.length==0){say("No current notifications available.");return;}
        choose("Read current notifications from",packages,i->{
            notes=Briefing.read(packages[i]);
            brief.setText(notes.isEmpty()?"No eligible text. Secret and likely code messages are skipped.":Core.digest(notes));
        });
    }
    private void location(){
        if(checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)!=PackageManager.PERMISSION_GRANTED){
            requestPermissions(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION,Manifest.permission.ACCESS_FINE_LOCATION},7);return;
        }
        LocationManager lm=getSystemService(LocationManager.class);
        String provider=lm.isProviderEnabled(LocationManager.GPS_PROVIDER) &&
            checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED?
            LocationManager.GPS_PROVIDER:LocationManager.FUSED_PROVIDER;
        if(!lm.isProviderEnabled(provider)){say("Enable location first.");return;}
        if(gps!=null)gps.cancel();
        gps=new CancellationSignal();say("Waiting for a single location fix…");
        lm.getCurrentLocation(provider,gps,getMainExecutor(),l->{
            if(l==null){say("No location fix available.");return;}
            String coords=String.format(Locale.US,"%.6f, %.6f (±%.0f m)",l.getLatitude(),l.getLongitude(),l.getAccuracy());
            say("Review coordinates in Memory before saving.");Vault.save(this,"Parked here · "+coords);
        });
    }
    @Override public void onRequestPermissionsResult(int req,String[] p,int[] g){
        super.onRequestPermissionsResult(req,p,g);
        if(req==7 && g.length>0 && g[0]==PackageManager.PERMISSION_GRANTED)location();
    }
    private void run(int i){
        switch(i){
            case 0 -> go(MainActivity.class);
            case 1 -> go(Studio.class);
            case 2 -> go(Vault.class);
            case 3 -> go(Hardware.class);
            case 4 -> open(new Intent(Settings.ACTION_SOUND_SETTINGS));
            case 5 -> open(PhoneAI.launch(this));
        }
    }
    private void tag(){
        nfc=NfcAdapter.getDefaultAdapter(this);
        if(nfc==null||!nfc.isEnabled()){say("NFC unavailable or off.");return;}
        say("Hold the phone against an NDEF text tag.");
        nfc.enableReaderMode(this,t->{
            android.nfc.tech.Ndef n=android.nfc.tech.Ndef.get(t);
            NdefMessage message=n==null?null:n.getCachedNdefMessage();
            if(message!=null) for(NdefRecord record:message.getRecords()){
                if(record.getTnf()!=NdefRecord.TNF_WELL_KNOWN || !java.util.Arrays.equals(record.getType(),NdefRecord.RTD_TEXT)) continue;
                byte[] b=record.getPayload();
                if(b.length<2||b.length>100||(b[0]&128)!=0)continue;
                int start=1+(b[0]&63);if(start>=b.length)continue;
                String text=new String(b,start,b.length-start,StandardCharsets.UTF_8);
                for(int i=0;i<TAGS.length;i++)if(text.equals("moto:"+TAGS[i])){
                    int action=i;
                    ui(()->{if(hasWindowFocus()){
                        nfc.disableReaderMode(this);confirm("NFC shortcut","Open "+ROUTINES[action]+"?",()->run(action));
                    }});return;
                }
            }
            ui(()->say("Unrecognized tag. No action taken."));
        },NfcAdapter.FLAG_READER_NFC_A|NfcAdapter.FLAG_READER_NFC_B|NfcAdapter.FLAG_READER_NFC_F|NfcAdapter.FLAG_READER_NFC_V,null);
    }
    @Override protected void onPause(){
        if(nfc!=null)nfc.disableReaderMode(this);
        if(gps!=null)gps.cancel();
        super.onPause();
    }
    @Override protected void onStop(){
        notes="";brief.setText("Choose Catch up to read a fresh briefing.");super.onStop();
    }
}
