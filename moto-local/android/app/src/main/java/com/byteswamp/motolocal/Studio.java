package com.byteswamp.motolocal;

import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.graphics.pdf.PdfRenderer;
import android.os.ParcelFileDescriptor;
import android.os.Bundle;
import android.provider.MediaStore;
import android.widget.*;
import androidx.core.content.FileProvider;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.label.*;
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions;
import com.google.mlkit.vision.text.*;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import java.io.*;
import java.util.concurrent.TimeUnit;

public final class Studio extends Page {
    private ImageView preview;
    private EditText extracted,question;
    private Bitmap current;
    private File photo;
    private Uri pdf;
    private int pageNumber,pageCount;
    private LinearLayout navigation;
    private int sequence;
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        screen("Studio","Camera, image and document tools");
        if(state!=null && state.getString("photo")!=null)photo=new File(state.getString("photo"));
        add(row(primary("Camera",this::camera),btn("Open image",()->startActivityForResult(
                new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE),2))));
        add(btn("Open PDF from phone or USB",()->startActivityForResult(
                new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("application/pdf").addCategory(Intent.CATEGORY_OPENABLE),4)));
        navigation=row(btn("Previous",()->page(pageNumber-1)),btn("Next page",()->page(pageNumber+1)));
        navigation.setVisibility(android.view.View.GONE);add(navigation);
        preview=new ImageView(this);preview.setAdjustViewBounds(true);preview.setMaxHeight(dp(300));
        preview.setContentDescription("Selected image");add(preview);
        section("LOCAL SCAN");
        extracted=field("Extracted text and image labels",Core.MAX_TEXT);add(extracted);
        add(row(btn("Save text",()->Vault.save(this,extracted.getText().toString())),
                btn("Ask about text",()->ask("Use only this scan as context:\n"+extracted.getText()+"\n\nQuestion: "))));
        section("VISUAL QUESTIONS");
        question=field("Ask about the photo or describe colors",1500);add(question);
        add(primary("Ask system AI about image",this::vision));
        add(text("Requires on-device image support. The text option uses Latin OCR and labels only.",14,MUTED));
        section("WALLPAPER");
        add(text("Make a 1080 × 1920 landscape. Type colors or three hex codes above. A local model can suggest the palette.",15,MUTED));
        add(row(btn("Draw",()->draw(question.getText().toString(),question.getText().toString())),
            btn("AI palette",this::palette),btn("Save PNG",this::export)));
        add(btn("Open Moto AI for Image Studio",()->open(PhoneAI.launch(this))));
        Uri shared=getIntent().getData();
        if(shared!=null)scan(shared,null);
    }
    private void draw(String seed,String palette){
        hidePdf();sequence++;current=Artwork.landscape(seed,palette);
        preview.setImageBitmap(current);extracted.setText("");scroll.smoothScrollTo(0,0);
        say("Rendered wallpaper · Save PNG to keep it");
    }
    private void palette(){
        String text=question.getText().toString();
        if(text.isBlank()){say("Enter a palette description.");return;}
        int id=++sequence;
        task(()->Engine.answer(this,"","Give three HTML colors as #RRGGBB, separated by spaces, for this scene: "+text,
                null,s->ui(()->say(s)),s->{}),s->{if(id==sequence){
                    if(s.matches("(?s).*#[a-fA-F0-9]{6}.*"))draw(text,s);
                    else say("No color codes returned. Try Draw with your own colors.");
                }});
    }
    private void export(){
        if(current==null){say("Choose or create an image first.");return;}
        startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("image/png")
                .putExtra(Intent.EXTRA_TITLE,"Moto-local.png"),3);
    }
    private void vision(){
        Bitmap bitmap=current;String prompt=question.getText().toString();
        if(bitmap==null||prompt.isBlank()){say("Choose an image and enter a question.");return;}
        int id=++sequence;
        task(()->Engine.answer(this,"",prompt,bitmap,s->ui(()->say(s)),s->{}),
            s->{if(id==sequence){card(s);bottom();say("Answered by Android AICore");}});
    }
    private void camera(){
        try{
            File folder=new File(getCacheDir(),"capture");folder.mkdirs();
            File[] stale=folder.listFiles();
            if(stale!=null)for(File f:stale)if(f.lastModified()<System.currentTimeMillis()-86400000)f.delete();
            photo=File.createTempFile("scan",".jpg",folder);
            Uri uri=FileProvider.getUriForFile(this,getPackageName()+".capture",photo);
            Intent i=new Intent(MediaStore.ACTION_IMAGE_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT,uri)
                .addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION|Intent.FLAG_GRANT_READ_URI_PERMISSION);
            i.setClipData(ClipData.newRawUri("Capture",uri));startActivityForResult(i,1);
        }catch(Exception e){if(photo!=null)photo.delete();say("Open the Motorola camera and share an image instead.");}
    }
    @Override protected void onSaveInstanceState(Bundle b){
        super.onSaveInstanceState(b);if(photo!=null)b.putString("photo",photo.getAbsolutePath());
    }
    @Override protected void onActivityResult(int req,int result,Intent data){
        super.onActivityResult(req,result,data);
        if(req==1){
            if(photo!=null){
                if(result==RESULT_OK)scan(null,photo);else photo.delete();
                photo=null;
            }
        }else if(result==RESULT_OK && data!=null && data.getData()!=null){
            if(req==2)scan(data.getData(),null);
            if(req==4){pdf=data.getData();pageCount=1;page(0);}
            if(req==3 && current!=null){
                Bitmap bitmap=current;
                task(()->{
                    try(OutputStream out=getContentResolver().openOutputStream(data.getData(),"wt")){
                        if(!bitmap.compress(Bitmap.CompressFormat.PNG,100,out))throw new IOException("Write failed");
                    }
                    return "Image exported";
                },this::say);
            }
        }
    }
    private void hidePdf(){
        pdf=null;navigation.setVisibility(android.view.View.GONE);
    }
    private void page(int index){
        if(index<0 || index>=pageCount || pdf==null)return;
        pageNumber=index;
        Uri source=pdf;
        analyze(()->{
            try(ParcelFileDescriptor fd=getContentResolver().openFileDescriptor(source,"r");
                PdfRenderer renderer=new PdfRenderer(fd);
                PdfRenderer.Page page=renderer.openPage(index)){
                int total=renderer.getPageCount();
                float scale=2048f/Math.max(page.getWidth(),page.getHeight());
                Bitmap bitmap=Bitmap.createBitmap(Math.max(1,Math.round(page.getWidth()*scale)),
                        Math.max(1,Math.round(page.getHeight()*scale)),Bitmap.Config.ARGB_8888);
                bitmap.eraseColor(Color.WHITE);
                page.render(bitmap,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                ui(()->{
                    if(source.equals(pdf) && index==pageNumber){
                        navigation.setVisibility(android.view.View.VISIBLE);
                        pageCount=total;
                        ((Button)navigation.getChildAt(0)).setText("‹  "+(index+1)+" of "+total);
                        navigation.getChildAt(0).setEnabled(index>0);navigation.getChildAt(1).setEnabled(index+1<total);
                    }
                });
                return bitmap;
            }
        });
    }
    private void scan(Uri uri,File file){
        hidePdf();
        analyze(()->{
            try {
                ImageDecoder.Source src=file!=null?ImageDecoder.createSource(file):ImageDecoder.createSource(getContentResolver(),uri);
                return ImageDecoder.decodeBitmap(src,(decoder,info,source)->{
                    int w=info.getSize().getWidth(),h=info.getSize().getHeight();
                    decoder.setTargetSampleSize(Math.max(1,(Math.max(w,h)+2047)/2048));
                    decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                });
            } finally {if(file!=null)file.delete();}
        });
    }
    private void analyze(java.util.concurrent.Callable<Bitmap> source){
        int id=++sequence;say("Scanning locally…");extracted.setText("");current=null;preview.setImageDrawable(null);
        task(()->{
            Bitmap b=source.call();
            ui(()->{if(id==sequence){current=b;preview.setImageBitmap(b);}});
            InputImage input=InputImage.fromBitmap(b,0);
            StringBuilder labels=new StringBuilder();
            try(ImageLabeler labeler=ImageLabeling.getClient(ImageLabelerOptions.DEFAULT_OPTIONS)){
                for(ImageLabel l:Tasks.await(labeler.process(input),30,TimeUnit.SECONDS)){
                    if(l.getConfidence()>=.65f)labels.append(l.getText()).append(" ");
                }
            }catch(Exception ignored){}
            try(TextRecognizer ocr=TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)){
                labels.append("\n").append(Tasks.await(ocr.process(input),30,TimeUnit.SECONDS).getText());
            }catch(Exception failure){labels.append("\n[OCR unavailable]");}
            return labels.toString().trim();
        },s->{if(id==sequence){extracted.setText(s);say(s.isEmpty()?"No readable text or labels":"Review scan · labels are estimates");}});
    }
}
