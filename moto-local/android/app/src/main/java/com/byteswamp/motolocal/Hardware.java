package com.byteswamp.motolocal;
import android.content.*;
import android.hardware.*;
import android.os.Bundle;
import android.widget.*;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.*;

public final class Hardware extends Page implements SensorEventListener {
    private SensorManager sensors;
    private TextView live,results,history;
    private final Map<Integer,String> values=new TreeMap<>();
    private final StringBuilder report=new StringBuilder();
    private boolean monitoring;
    private long last;
    private void group(String name,String body){
        section(name);card(body);report.append(name).append("\n").append(body).append("\n\n");
    }
    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);
        screen("Hardware","On this phone · readings at page open");
        sensors=getSystemService(SensorManager.class);
        group("SYSTEM",Device.summary(this));
        add(row(btn("Refresh",this::recreate),btn("Export report",()->startActivityForResult(
            new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("text/plain").putExtra(Intent.EXTRA_TITLE,"Moto-local.txt"),2))));
        add(row(btn("Save baseline",()->{
            Engine.prefs(this).edit().putString("baseline",report.toString()).apply();say("Baseline stored on this device.");
        }),btn("Compare",this::compare)));
        add(btn("Forget baseline",()->{Engine.prefs(this).edit().remove("baseline").apply();say("Baseline cleared");}));
        section("COMPUTE");
        results=card(Engine.prefs(this).getString("results","No benchmark yet. Hardware listings do not prove acceleration."));
        add(primary("Test accelerators and optimize",()->confirm("Run foreground benchmark?",
            "This can temporarily heat your phone. Tests an NNAPI operation, then available CPU and Vulkan settings with an imported model. Leave this page open.",()->{
                say("Testing drivers…");
                task(()->Engine.benchmark(this,s->ui(()->say(s))),s->{results.setText(s);say("Test complete");});
            })));
        add(btn("Performance settings",()->choose("Imported model",new String[]{"Battery · two threads","Balanced · four threads","Follow benchmark"},i->{
            int selected=i==0?2:i==1?4:Engine.prefs(this).getInt("measured",2);
            Engine.prefs(this).edit().putInt("best",selected).apply();
            say(Engine.label(selected)+" · heat and low memory can override");
        })));
        group("PHONE AI",PhoneAI.inventory(this));
        task(()->{
            try(PhoneAI ai=new PhoneAI()){return ai.inspect();}
            catch(Exception|LinkageError ex){return "Unavailable or not initialized";}
        },s->group("ANDROID PROMPT API",s));
        group("DISPLAY & CAPABILITIES",Device.features(this));
        group("CAMERA IDS & PHYSICAL LENSES",Device.cameras(this));
        group("CONNECTIONS",Device.routes(this));
        section("LIVE SENSORS");
        live=card("Motion, proximity, light, pressure and compass. Only while this page is visible.");
        add(btn("Start / stop readings",this::toggle));
        group("ALL REPORTED SENSORS",Device.sensors(this));
        section("CHARGING HISTORY");
        history=card("");updateHistory();
        add(btn("Toggle hourly charging checks",()->{ChargeJob.toggle(this);updateHistory();}));
        add(text("Opt in to keep up to 12 battery, temperature and storage snapshots while charging. Turning off clears them. Scheduling resets after reboot.",14,MUTED));
        task(()->"Vulkan · "+Native.gpu()+"\nNNAPI · "+Native.accelerators(false),s->group("EXPOSED DRIVERS",s));
    }
    private void compare(){
        String saved=Engine.prefs(this).getString("baseline","");
        if(saved.isEmpty()){say("Save a baseline first.");return;}
        List<String> past=Arrays.asList(saved.split("\n")), now=Arrays.asList(report.toString().split("\n"));
        StringBuilder delta=new StringBuilder();
        for(String s:past)if(!now.contains(s))delta.append("− ").append(s).append("\n");
        for(String s:now)if(!past.contains(s))delta.append("+ ").append(s).append("\n");
        card(delta.length()==0?"No changes detected":delta.toString());bottom();
    }
    private void updateHistory(){
        history.setText((ChargeJob.enabled(this)?"Enabled":"Off")+"\n"+Engine.prefs(this).getString("charge",""));
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(result!=RESULT_OK || data==null || data.getData()==null)return;
        String snapshot=report+"\n"+results.getText();
        task(()->{
            try(OutputStream out=getContentResolver().openOutputStream(data.getData(),"wt")){
                out.write(snapshot.getBytes(StandardCharsets.UTF_8));
            }
            return "Report exported";
        },this::say);
    }
    private void toggle(){
        if(monitoring){pauseSensors();return;}
        values.clear();
        for(int type:new int[]{Sensor.TYPE_ACCELEROMETER,Sensor.TYPE_GYROSCOPE,Sensor.TYPE_PROXIMITY,
                Sensor.TYPE_LIGHT,Sensor.TYPE_PRESSURE,Sensor.TYPE_MAGNETIC_FIELD,Sensor.TYPE_ROTATION_VECTOR}){
            Sensor sensor=sensors.getDefaultSensor(type);
            if(sensor!=null) monitoring|=sensors.registerListener(this,sensor,SensorManager.SENSOR_DELAY_NORMAL);
        }
        if(!monitoring)live.setText("No supported sensors available");
    }
    private void pauseSensors(){sensors.unregisterListener(this);monitoring=false;live.setText("Readings paused");}
    @Override protected void onPause(){super.onPause();if(monitoring)pauseSensors();}
    @Override public void onSensorChanged(SensorEvent event){
        if(!monitoring)return;
        StringBuilder s=new StringBuilder(event.sensor.getName()+"  ");
        if(event.sensor.getType()==Sensor.TYPE_ROTATION_VECTOR){
            float[] matrix=new float[9];
            SensorManager.getRotationMatrixFromVector(matrix,event.values);
            double angle=Math.toDegrees(SensorManager.getOrientation(matrix,new float[3])[0]);
            s.append(Math.round((angle+360)%360)).append("° magnetic");
        }else for(float v:event.values)s.append(String.format(Locale.US,"%.2f ",v));
        values.put(event.sensor.getType(),s.toString());
        if(event.timestamp-last>300000000L){live.setText(String.join("\n",values.values()));last=event.timestamp;}
    }
    @Override public void onAccuracyChanged(Sensor s,int a){}
}
