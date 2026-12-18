package com.byteswamp.motolocal;
import android.graphics.*;
import java.util.Random;
import java.util.regex.*;

final class Artwork {
    // Only color data can cross from the language model into the renderer.
    static Bitmap landscape(String prompt,String palette){
        Bitmap picture=Bitmap.createBitmap(1080,1920,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(picture);
        Random rng=new Random(prompt.hashCode());
        float base=rng.nextInt(360);
        int[] colors=new int[3];
        Matcher matcher=Pattern.compile("#[0-9a-fA-F]{6}\\b").matcher(palette);
        for(int i=0;i<3;i++) colors[i]=matcher.find()?Color.parseColor(matcher.group()):
            Color.HSVToColor(new float[]{(base+50*i)%360,.63f,.45f+i*.24f});
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new LinearGradient(0,0,0,1500,colors[0],colors[2],Shader.TileMode.CLAMP));
        canvas.drawPaint(p);p.setShader(null);
        p.setColor(0xffffefc7);
        for(int i=0;i<140;i++)canvas.drawCircle(rng.nextInt(1080),rng.nextInt(950),rng.nextFloat()*2,p);
        canvas.drawCircle(260+rng.nextInt(560),560+rng.nextInt(310),100+rng.nextInt(180),p);
        for(int i=0;i<8;i++){
            Path ridge=new Path();ridge.moveTo(0,1920);
            float phase=rng.nextFloat()*6, freq=140+rng.nextFloat()*140;
            for(int x=0;x<=1080;x+=4){
                double y=950+i*121+122*Math.sin(phase+x/freq)+25*Math.sin(x/58.0+phase);
                ridge.lineTo(x,(float)y);
            }
            ridge.lineTo(1080,1920);ridge.close();
            p.setShader(new LinearGradient(0,820+i*116,0,1390+i*105,colors[1],0xff071528,Shader.TileMode.CLAMP));
            canvas.drawPath(ridge,p);
            p.setShader(null);p.setColor(Color.argb(30+i*20,6,15,30));canvas.drawPath(ridge,p);
        }
        return picture;
    }
}
