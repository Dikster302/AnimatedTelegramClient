package com.dikster.specialgram;

import android.app.Dialog;
import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.Window;
import android.view.WindowManager;
import android.widget.*;
import java.io.File;
import java.io.FileOutputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Photo-story editor with rotation, adjustable crop, color filters and text overlay. */
public final class NativeStoryPhotoEditorDialog {
    public interface Callback {
        void onSaved(File file);
        void onCancel();
        void onError(String message);
    }
    private static final ExecutorService WORKER=Executors.newSingleThreadExecutor();
    private static final Handler MAIN=new Handler(Looper.getMainLooper());
    private NativeStoryPhotoEditorDialog(){}

    public static void show(Context context,File source,int panel,int text,int muted,int accent,Callback callback){
        if(context==null||source==null||!source.isFile()||callback==null){
            if(callback!=null)callback.onError("Фотография для редактора не найдена");return;
        }
        Bitmap preview=decode(source,900,1600);
        if(preview==null){callback.onError("Не удалось открыть фотографию");return;}
        Dialog dialog=new Dialog(context);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout root=new LinearLayout(context);root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(context,16),dp(context,12),dp(context,16),dp(context,12));
        root.setBackgroundColor(Color.BLACK);
        LinearLayout header=new LinearLayout(context);header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title=label(context,"Редактор истории",Color.WHITE,19,true);
        header.addView(title,new LinearLayout.LayoutParams(0,dp(context,42),1));
        TextView cancel=label(context,"Отмена",0xFFB8C2CE,14,false);header.addView(cancel);root.addView(header);
        FrameLayout frame=new FrameLayout(context);
        GradientDrawable frameBg=new GradientDrawable();frameBg.setColor(0xFF101318);frameBg.setCornerRadius(dp(context,14));
        frame.setBackground(frameBg);frame.setClipToOutline(true);
        LinearLayout.LayoutParams frameParams=new LinearLayout.LayoutParams(-1,0,1);
        frameParams.topMargin=dp(context,8);frameParams.bottomMargin=dp(context,10);root.addView(frame,frameParams);
        ImageView image=new ImageView(context);image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        image.setImageBitmap(preview);frame.addView(image,new FrameLayout.LayoutParams(-1,-1));
        TextView overlay=new TextView(context);overlay.setTextColor(Color.WHITE);overlay.setTextSize(25);
        overlay.setTypeface(Typeface.create("sans-serif-medium",0));overlay.setGravity(Gravity.CENTER);
        overlay.setShadowLayer(dp(context,4),0,dp(context,2),0xCC000000);overlay.setPadding(dp(context,20),dp(context,12),dp(context,20),dp(context,12));
        overlay.setMaxLines(5);overlay.setVisibility(android.view.View.GONE);
        frame.addView(overlay,new FrameLayout.LayoutParams(-1,-2,Gravity.CENTER));

        int[] rotation={0},filter={0};float[] zoom={1f};String[] caption={""};
        TextView rotate=tool(context,"↻ Повернуть",text),look=tool(context,"Фильтр: Обычный",text),addText=tool(context,"Добавить текст",text);
        root.addView(rotate);root.addView(look);root.addView(addText);
        TextView zoomLabel=label(context,"Кадрирование · 100%",muted,12,false);
        LinearLayout.LayoutParams zl=new LinearLayout.LayoutParams(-1,-2);zl.topMargin=dp(context,7);root.addView(zoomLabel,zl);
        SeekBar crop=new SeekBar(context);crop.setMax(80);crop.setProgressTintList(android.content.res.ColorStateList.valueOf(accent));
        crop.setThumbTintList(android.content.res.ColorStateList.valueOf(accent));root.addView(crop,new LinearLayout.LayoutParams(-1,dp(context,32)));
        Runnable refresh=()->{
            image.setRotation(rotation[0]);image.setScaleX(zoom[0]);image.setScaleY(zoom[0]);
            image.setColorFilter(filter(filter[0]));overlay.setText(caption[0]);
            overlay.setVisibility(caption[0].trim().isEmpty()?android.view.View.GONE:android.view.View.VISIBLE);
            String[] names={"Обычный","Ч/Б","Тёплый","Холодный"};
            look.setText("Фильтр: "+names[filter[0]]);
            zoomLabel.setText("Кадрирование · "+Math.round(zoom[0]*100)+"%");
        };
        crop.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar s,int p,boolean user){zoom[0]=1f+p/100f;refresh.run();}
            public void onStartTrackingTouch(SeekBar s){} public void onStopTrackingTouch(SeekBar s){}
        });
        rotate.setOnClickListener(v->{rotation[0]=(rotation[0]+90)%360;refresh.run();});
        look.setOnClickListener(v->{filter[0]=(filter[0]+1)%4;refresh.run();});
        addText.setOnClickListener(v->{
            EditText input=new EditText(context);input.setText(caption[0]);input.setHint("Текст поверх фотографии");
            input.setTextColor(text);input.setHintTextColor(muted);input.setMaxLines(5);
            input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(120)});
            new android.app.AlertDialog.Builder(context).setTitle("Текст истории").setView(input)
                    .setNegativeButton("Отмена",null).setPositiveButton("Применить",(d,w)->{
                        caption[0]=input.getText()==null?"":input.getText().toString().trim();refresh.run();
                    }).show();
        });
        LinearLayout footer=new LinearLayout(context);footer.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
        TextView save=tool(context,"Сохранить и продолжить",accent);footer.addView(save);root.addView(footer);
        boolean[] finished={false};
        Runnable cancelAction=()->{if(!finished[0]){finished[0]=true;image.setImageDrawable(null);if(!preview.isRecycled())preview.recycle();callback.onCancel();}};
        cancel.setOnClickListener(v->{dialog.dismiss();cancelAction.run();});
        save.setOnClickListener(v->{
            if(finished[0])return;
            save.setEnabled(false);save.setText("Сохраняю…");
            cancel.setEnabled(false);dialog.setCancelable(false);
            int r=rotation[0],f=filter[0];float z=zoom[0];String t=caption[0];
            WORKER.execute(()->{
                File result=null;String error=null;
                try{result=render(source,r,f,z,t,context);}catch(Exception e){error=e.getMessage()==null?"Не удалось обработать фото":e.getMessage();}
                File done=result;String failure=error;
                MAIN.post(()->{
                    image.setImageDrawable(null);
                    if(!preview.isRecycled())preview.recycle();
                    if(failure==null&&done!=null){finished[0]=true;dialog.dismiss();callback.onSaved(done);}
                    else{
                        save.setEnabled(true);save.setText("Повторить сохранение");
                        cancel.setEnabled(true);dialog.setCancelable(true);
                        callback.onError(failure==null?"Не удалось сохранить фото":failure);
                    }
                });
            });
        });
        dialog.setContentView(root);dialog.setCanceledOnTouchOutside(false);
        dialog.setOnCancelListener(d->cancelAction.run());
        Window window=dialog.getWindow();
        if(window!=null){window.setBackgroundDrawableResource(android.R.color.black);window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams a=window.getAttributes();a.width=-1;a.height=-1;a.dimAmount=.35f;window.setAttributes(a);}
        dialog.show();if(window!=null)window.setLayout(-1,-1);
        com.dikster.specialgram.anim.SpecialgramAnimations.animateDialogIn(root);
        refresh.run();
    }

    private static File render(File source,int rotation,int filter,float zoom,String text,Context context)throws Exception{
        Bitmap decoded=decode(source,2160,3840);if(decoded==null)throw new IllegalStateException("Не удалось прочитать фотографию");
        Bitmap rotated=null,out=null;
        try{
            Matrix matrix=new Matrix();matrix.postRotate(rotation);
            rotated=rotation==0?decoded:Bitmap.createBitmap(decoded,0,0,decoded.getWidth(),decoded.getHeight(),matrix,true);
            out=Bitmap.createBitmap(1080,1920,Bitmap.Config.ARGB_8888);Canvas canvas=new Canvas(out);canvas.drawColor(Color.BLACK);
            float scale=Math.max(1080f/rotated.getWidth(),1920f/rotated.getHeight())*zoom;
            float w=rotated.getWidth()*scale,h=rotated.getHeight()*scale,x=(1080-w)/2f,y=(1920-h)/2f;
            Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);paint.setColorFilter(filter(filter));
            canvas.drawBitmap(rotated,null,new RectF(x,y,x+w,y+h),paint);
            if(text!=null&&!text.trim().isEmpty()){
                android.text.TextPaint tp=new android.text.TextPaint(Paint.ANTI_ALIAS_FLAG);tp.setColor(Color.WHITE);tp.setTextSize(72);
                tp.setTypeface(Typeface.create("sans-serif-medium",0));tp.setShadowLayer(9,0,4,0xCC000000);
                String value=text.trim();
                android.text.StaticLayout layout=android.text.StaticLayout.Builder.obtain(value,0,value.length(),tp,900)
                        .setAlignment(android.text.Layout.Alignment.ALIGN_CENTER).setIncludePad(false).build();
                canvas.save();canvas.translate(90,(1920-layout.getHeight())/2f);layout.draw(canvas);canvas.restore();
            }
            File target=new File(context.getCacheDir(),"specialgram_story_edited_"+System.currentTimeMillis()+".jpg");
            try{
                try(FileOutputStream stream=new FileOutputStream(target)){
                    if(!out.compress(Bitmap.CompressFormat.JPEG,90,stream))throw new IllegalStateException("Не удалось сохранить фотографию");
                }
                if(target.length()==0||target.length()>10L*1024L*1024L)
                    throw new IllegalStateException("Готовое фото превышает лимит 10 МБ");
                return target;
            }catch(Exception failure){
                //noinspection ResultOfMethodCallIgnored
                target.delete();
                throw failure;
            }
        }finally{
            if(out!=null&&!out.isRecycled())out.recycle();
            if(rotated!=null&&rotated!=decoded&&!rotated.isRecycled())rotated.recycle();
            if(!decoded.isRecycled())decoded.recycle();
        }
    }
    private static Bitmap decode(File file,int maxW,int maxH){
        BitmapFactory.Options b=new BitmapFactory.Options();b.inJustDecodeBounds=true;BitmapFactory.decodeFile(file.getAbsolutePath(),b);
        if(b.outWidth<=0||b.outHeight<=0)return null;int sample=1;
        while(b.outWidth/sample>maxW||b.outHeight/sample>maxH)sample*=2;
        BitmapFactory.Options o=new BitmapFactory.Options();o.inSampleSize=sample;return BitmapFactory.decodeFile(file.getAbsolutePath(),o);
    }
    private static ColorMatrixColorFilter filter(int mode){
        ColorMatrix m=new ColorMatrix();
        if(mode==1)m.setSaturation(0);
        else if(mode==2)m.set(new float[]{1.08f,0,0,0,12,0,1,0,0,3,0,0,.88f,0,-8,0,0,0,1,0});
        else if(mode==3)m.set(new float[]{.90f,0,0,0,-5,0,1,0,0,4,0,0,1.12f,0,12,0,0,0,1,0});
        return new ColorMatrixColorFilter(m);
    }
    private static TextView tool(Context c,String value,int color){
        TextView v=label(c,value,color,14,true);v.setGravity(Gravity.CENTER);v.setPadding(dp(c,12),dp(c,8),dp(c,12),dp(c,8));
        GradientDrawable bg=new GradientDrawable();bg.setColor(0xFF202833);bg.setCornerRadius(dp(c,10));v.setBackground(bg);
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(c,40));p.topMargin=dp(c,4);v.setLayoutParams(p);return v;
    }
    private static TextView label(Context c,String value,int color,int size,boolean bold){
        TextView v=new TextView(c);v.setText(value);v.setTextColor(color);v.setTextSize(size);v.setGravity(Gravity.CENTER_VERTICAL);
        if(bold)v.setTypeface(Typeface.create("sans-serif-medium",0));return v;
    }
    private static int dp(Context c,float n){return Math.round(n*c.getResources().getDisplayMetrics().density);}
}
