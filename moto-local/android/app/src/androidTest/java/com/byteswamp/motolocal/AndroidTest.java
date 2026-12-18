package com.byteswamp.motolocal;
import android.content.*;
import android.content.pm.*;
import android.view.WindowManager;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import static org.junit.Assert.*;

public class AndroidTest {
    private final Context app=InstrumentationRegistry.getInstrumentation().getTargetContext();
    @Test public void noInternetOrAutomaticMic(){
        assertEquals(PackageManager.PERMISSION_DENIED,app.checkSelfPermission(android.Manifest.permission.INTERNET));
        assertEquals(PackageManager.PERMISSION_DENIED,app.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO));
        assertEquals("",Engine.installed(app));
    }
    @Test public void mainAndToolsOpenWithoutServices(){
        for(Class<? extends Page> page:java.util.List.of(MainActivity.class,Models.class,Hardware.class,Studio.class,Tools.class)){
            try(ActivityScenario<? extends Page> scenario=ActivityScenario.launch(page)){
                scenario.onActivity(a->{
                    assertNotNull(a.body);
                    assertTrue(a.body.getChildCount()>0);
                    assertTrue((a.getWindow().getAttributes().flags & WindowManager.LayoutParams.FLAG_SECURE)!=0);
                });
            }
        }
    }
    @Test public void shareRequiresReview(){
        Intent share=new Intent(app,Incoming.class).setAction(Intent.ACTION_SEND)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).setType("text/plain").putExtra(Intent.EXTRA_TEXT,"Do not execute");
        try(ActivityScenario<Incoming> scenario=ActivityScenario.launch(share)){
            scenario.onActivity(a->assertEquals(2,a.body.getChildCount()));
        }
    }
    @Test public void handoffStartsProtected(){
        Intent review=new Intent(app,MotoHandoff.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra("review","A harmless example");
        try(ActivityScenario<MotoHandoff> scenario=ActivityScenario.launch(review)){
            scenario.onActivity(a->{
                assertTrue((a.getWindow().getAttributes().flags & WindowManager.LayoutParams.FLAG_SECURE)!=0);
                assertFalse(a.getIntent().hasExtra("review"));
            });
        }
    }
    @Test public void artworkAndServiceInventory(){
        assertEquals(1920,Artwork.landscape("ocean","#123456").getHeight());
        assertTrue(PhoneAI.inventory(app).contains("Action Core"));
        assertTrue(Device.summary(app).contains("RAM"));
    }
}
