package com.byteswamp.motolocal;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.hardware.*;
import android.hardware.camera2.*;
import android.hardware.usb.UsbManager;
import android.media.*;
import android.net.*;
import android.nfc.NfcAdapter;
import android.os.*;
import android.speech.SpeechRecognizer;
import android.view.Display;
import java.util.*;

final class Device {
    static String gb(long bytes){return String.format(Locale.US,"%.2f GiB",bytes/1073741824.0);}
    static String power(Context c){
        BatteryManager bm=c.getSystemService(BatteryManager.class);
        Intent i=c.registerReceiver(null,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        int plug=i==null?0:i.getIntExtra(BatteryManager.EXTRA_PLUGGED,0);
        String source=switch(plug){case 1->"AC";case 2->"USB";case 4->"wireless";default->"battery";};
        PowerManager pm=c.getSystemService(PowerManager.class);
        int temp=i==null?-1:i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE,-1);
        return bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)+"% · "+source+
                (temp<0?"":" · battery "+temp/10f+" °C")+"\nThermal status "+pm.getCurrentThermalStatus()+
                "/6 · saver "+(pm.isPowerSaveMode()?"on":"off")+"\nFree storage "+gb(c.getFilesDir().getUsableSpace());
    }
    static String summary(Context c){
        ActivityManager.MemoryInfo m=Engine.memory(c);
        return Build.MANUFACTURER+" "+Build.MODEL+" · Android "+Build.VERSION.RELEASE+"\n"+
            "Build "+Build.DISPLAY+"\nSecurity patch "+Build.VERSION.SECURITY_PATCH+"\n"+
            Build.SOC_MANUFACTURER+" "+Build.SOC_MODEL+" / "+Build.HARDWARE+"\n"+
            Runtime.getRuntime().availableProcessors()+" CPU cores available · "+Build.SUPPORTED_ABIS[0]+"\n"+
            (Build.VERSION.SDK_INT>=34?gb(m.advertisedMem)+" advertised memory\n":"")+
            gb(m.totalMem)+" RAM visible to Android\n"+gb(m.availMem)+" available · "+gb(m.threshold)+" low threshold\n"+
            power(c);
    }
    static String features(Context c) {
        PackageManager pm=c.getPackageManager();
        StringBuilder out=new StringBuilder();
        Display d=c.getDisplay();
        if(d!=null) {
            Display.Mode mode=d.getMode();
            out.append(mode.getPhysicalWidth()).append(" × ").append(mode.getPhysicalHeight())
                .append(" · ").append(d.getRefreshRate()).append(" Hz\n");
            TreeSet<Integer> rates=new TreeSet<>();
            for(Display.Mode m:d.getSupportedModes())rates.add(Math.round(m.getRefreshRate()));
            out.append("Modes ").append(rates).append(" Hz · HDR ").append(d.isHdr()).append("\n");
        }
        for(String[] item:new String[][]{
                {"Fingerprint",PackageManager.FEATURE_FINGERPRINT},{"Face",PackageManager.FEATURE_FACE},
                {"Bluetooth LE",PackageManager.FEATURE_BLUETOOTH_LE},{"NFC",PackageManager.FEATURE_NFC},
                {"USB host",PackageManager.FEATURE_USB_HOST},{"GPS",PackageManager.FEATURE_LOCATION_GPS},
                {"Wi-Fi",PackageManager.FEATURE_WIFI},{"Cellular",PackageManager.FEATURE_TELEPHONY},
                {"eSIM",PackageManager.FEATURE_TELEPHONY_EUICC},{"Vulkan",PackageManager.FEATURE_VULKAN_HARDWARE_VERSION}}){
            out.append(item[0]).append(pm.hasSystemFeature(item[1])?" · advertised\n":" · not reported\n");
        }
        out.append("Offline speech · ").append(SpeechRecognizer.isOnDeviceRecognitionAvailable(c)?"service available":"unavailable");
        out.append("\nDefault assistant · ").append(c.getSystemService(android.app.role.RoleManager.class)
            .isRoleHeld(android.app.role.RoleManager.ROLE_ASSISTANT)?"Moto Local":"other or unset");
        out.append("\nHaptic motor · ").append(c.getSystemService(VibratorManager.class).getDefaultVibrator().hasVibrator());
        out.append("\nAI key, SAR, sensor hub, Dolby tuning and charging speeds · vendor controlled");
        return out.toString();
    }
    static String cameras(Context c) {
        CameraManager mgr=c.getSystemService(CameraManager.class);
        StringBuilder out=new StringBuilder();
        try {
            Set<String> ids=new LinkedHashSet<>(Arrays.asList(mgr.getCameraIdList()));
            for(String id:mgr.getCameraIdList())ids.addAll(mgr.getCameraCharacteristics(id).getPhysicalCameraIds());
            for(String id:ids){
                try {
                    CameraCharacteristics info=mgr.getCameraCharacteristics(id);
                    Integer face=info.get(CameraCharacteristics.LENS_FACING);
                    out.append("#").append(id).append(Objects.equals(face,0)?" front ":" rear/external ")
                        .append(Arrays.toString(info.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)))
                        .append(" mm\n").append(info.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE))
                        .append(" · zoom ").append(info.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE)).append("\n");
                }catch(Exception e){out.append("#").append(id).append(" restricted\n");}
            }
        }catch(Exception e){return "Camera inventory restricted";}
        return out.length()==0?"No cameras exposed":out.toString().trim();
    }
    static String routes(Context c){
        StringBuilder s=new StringBuilder();
        AudioManager am=c.getSystemService(AudioManager.class);
        for(AudioDeviceInfo d:am.getDevices(AudioManager.GET_DEVICES_INPUTS | AudioManager.GET_DEVICES_OUTPUTS)){
            String type=switch(d.getType()){
                case AudioDeviceInfo.TYPE_BUILTIN_MIC->"built-in mic";
                case AudioDeviceInfo.TYPE_BUILTIN_SPEAKER->"speaker";
                case AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
                        AudioDeviceInfo.TYPE_BLE_HEADSET,AudioDeviceInfo.TYPE_BLE_SPEAKER->"Bluetooth";
                case AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET->"USB audio";
                default->"audio type "+d.getType();
            };
            s.append(d.isSource()?"In · ":"Out · ").append(type).append("\n");
        }
        UsbManager usb=c.getSystemService(UsbManager.class);
        s.append("USB accessories visible · ").append(usb==null?0:usb.getDeviceList().size());
        NfcAdapter nfc=NfcAdapter.getDefaultAdapter(c);
        s.append("\nNFC · ").append(nfc==null?"absent":nfc.isEnabled()?"on":"off");
        try{
            // Transport only. Do not log addresses, SIM identifiers or SSIDs.
            ConnectivityManager cm=c.getSystemService(ConnectivityManager.class);
            NetworkCapabilities caps=cm.getNetworkCapabilities(cm.getActiveNetwork());
            s.append("\nNetwork · ").append(caps==null?"offline":caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)?
                "Wi-Fi":caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)?"cellular":"other");
            if(caps!=null)s.append(caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)?" · validated":" · unvalidated");
        }catch(SecurityException e){s.append("\nNetwork state restricted");}
        return s.toString();
    }
    static String sensors(Context c){
        TreeSet<String> names=new TreeSet<>();
        for(Sensor sensor:c.getSystemService(SensorManager.class).getSensorList(Sensor.TYPE_ALL)) names.add(sensor.getName());
        return String.join("\n",names);
    }
}
