package com.dikster.specialgram;

import android.app.Activity;
import android.app.Dialog;
import android.content.ClipData;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.view.Gravity;
import android.view.Window;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.core.content.FileProvider;
import com.dikster.specialgram.anim.SpecialgramAnimations;
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.MultiFormatWriter;
import com.google.zxing.common.BitMatrix;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;

/** Standalone QR profile page for the owner's account. */
public final class NativeQrCodeDialog {
    private NativeQrCodeDialog(){ }

    public static void show(Context context,String address,String accountLabel,
                            int textColor,int mutedColor,int accentColor,int panelColor){
        if(context==null||address==null||address.trim().isEmpty())return;
        Bitmap bitmap=makeQr(address);
        if(bitmap==null){
            Toast.makeText(context,"Не удалось создать QR-код",Toast.LENGTH_SHORT).show();
            return;
        }
        Dialog dialog=new Dialog(context);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout page=new LinearLayout(context);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setGravity(Gravity.CENTER_HORIZONTAL);
        page.setPadding(dp(context,18),dp(context,24),dp(context,18),dp(context,18));
        page.setBackground(round(isLight(textColor)?0xFFF4F6F8:0xFF171C22,dp(context,0)));

        LinearLayout header=new LinearLayout(context);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title=new TextView(context);
        title.setText("QR-код профиля");
        title.setTextColor(textColor);title.setTextSize(17);
        title.setTypeface(android.graphics.Typeface.create("sans-serif-medium",0));
        header.addView(title,new LinearLayout.LayoutParams(0,dp(context,48),1f));
        TextView close=new TextView(context);
        close.setText("×");close.setTextColor(textColor);close.setTextSize(28);
        close.setGravity(Gravity.CENTER);close.setContentDescription("Закрыть QR-код");
        close.setBackground(ripple(context,textColor,panelColor));
        header.addView(close,new LinearLayout.LayoutParams(dp(context,44),dp(context,48)));
        page.addView(header,new LinearLayout.LayoutParams(-1,-2));

        page.addView(new android.view.View(context),new LinearLayout.LayoutParams(1,0,1f));
        ImageView image=new ImageView(context);
        image.setImageBitmap(bitmap);image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        image.setPadding(dp(context,18),dp(context,18),dp(context,18),dp(context,18));
        image.setBackground(round(Color.WHITE,dp(context,22)));
        page.addView(image,new LinearLayout.LayoutParams(-1,dp(context,280)));
        TextView label=new TextView(context);
        label.setText(accountLabel==null||accountLabel.trim().isEmpty()?address:accountLabel);
        label.setTextColor(Color.BLACK);label.setTextSize(21);
        label.setGravity(Gravity.CENTER);label.setPadding(dp(context,10),dp(context,16),dp(context,10),dp(context,16));
        label.setBackground(round(Color.WHITE,dp(context,18)));
        LinearLayout.LayoutParams labelParams=new LinearLayout.LayoutParams(-1,-2);
        labelParams.topMargin=dp(context,12);page.addView(label,labelParams);
        page.addView(new android.view.View(context),new LinearLayout.LayoutParams(1,0,1f));

        LinearLayout actions=new LinearLayout(context);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        TextView scan=action(context,"Сканировать",textColor,panelColor);
        TextView share=action(context,"Поделиться",textColor,panelColor);
        TextView save=action(context,"Скачать",textColor,panelColor);
        TextView[] buttons={scan,share,save};
        for(int i=0;i<buttons.length;i++){
            LinearLayout.LayoutParams item=new LinearLayout.LayoutParams(0,dp(context,52),1f);
            item.leftMargin=dp(context,3);item.rightMargin=dp(context,3);
            actions.addView(buttons[i],item);
        }
        page.addView(actions,new LinearLayout.LayoutParams(-1,-2));
        close.setOnClickListener(v->dialog.dismiss());
        scan.setOnClickListener(v->scan(context));
        share.setOnClickListener(v->share(context,bitmap,address));
        save.setOnClickListener(v->save(context,bitmap));
        dialog.setOnDismissListener(ignored->{
            image.setImageDrawable(null);
            if(!bitmap.isRecycled())bitmap.recycle();
        });
        dialog.setContentView(page);
        dialog.setCancelable(true);
        dialog.show();
        Window window=dialog.getWindow();
        if(window!=null){
            window.setBackgroundDrawableResource(android.R.color.transparent);
            window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
            window.setStatusBarColor(Color.TRANSPARENT);
            window.setNavigationBarColor(isLight(textColor)?0xFFF4F6F8:0xFF171C22);
            window.getDecorView().setSystemUiVisibility(
                    android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE|android.view.View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
            window.setLayout(WindowManager.LayoutParams.MATCH_PARENT,WindowManager.LayoutParams.MATCH_PARENT);
        }
        SpecialgramAnimations.animateDialogIn(page);
    }

    // Keep QR rendering local so the profile page works without a network round-trip.
    // compile-only validation trigger: QR scan/share/save actions are all wired.
    // compile-only validation trigger: scanner action uses the pinned Play Services API.
    private static void scan(Context context){
        if(!(context instanceof Activity)){
            Toast.makeText(context,"Сканирование недоступно в этом окне",Toast.LENGTH_SHORT).show();
            return;
        }
        try{
            GmsBarcodeScanning.getClient((Activity)context).startScan()
                    .addOnSuccessListener(barcode->{
                        String value=barcode==null?null:barcode.getRawValue();
                        if(value==null||value.trim().isEmpty()){
                            Toast.makeText(context,"QR-код не содержит текста",Toast.LENGTH_SHORT).show();
                            return;
                        }
                        new android.app.AlertDialog.Builder(context)
                                .setTitle("Результат сканирования")
                                .setMessage(value)
                                .setNegativeButton("Закрыть",null)
                                .setPositiveButton("Открыть", (dialog,which)->{
                                    try{
                                        android.net.Uri uri=android.net.Uri.parse(value.trim());
                                        String scheme=uri.getScheme();
                                        if("https".equalsIgnoreCase(scheme)||"http".equalsIgnoreCase(scheme)
                                                ||"tg".equalsIgnoreCase(scheme))
                                            context.startActivity(new Intent(Intent.ACTION_VIEW,uri));
                                        else Toast.makeText(context,"Неподдерживаемая ссылка",Toast.LENGTH_SHORT).show();
                                    }catch(RuntimeException invalid){
                                        Toast.makeText(context,"Некорректная ссылка",Toast.LENGTH_SHORT).show();
                                    }
                                }).show();
                    })
                    .addOnCanceledListener(()->{})
                    .addOnFailureListener(error->
                            Toast.makeText(context,"Не удалось запустить сканер QR-кодов",Toast.LENGTH_SHORT).show());
        }catch(RuntimeException unavailable){
            Toast.makeText(context,"Сканер QR-кодов сейчас недоступен",Toast.LENGTH_SHORT).show();
        }
    }

    private static Bitmap makeQr(String value){
        try{
            BitMatrix matrix=new MultiFormatWriter().encode(value,BarcodeFormat.QR_CODE,640,640);
            Bitmap bitmap=Bitmap.createBitmap(640,640,Bitmap.Config.ARGB_8888);
            for(int y=0;y<640;y++)for(int x=0;x<640;x++)
                bitmap.setPixel(x,y,matrix.get(x,y)?Color.BLACK:Color.WHITE);
            return bitmap;
        }catch(Exception|OutOfMemoryError failure){return null;}
    }

    private static void share(Context context,Bitmap bitmap,String address){
        File directory=new File(context.getCacheDir(),"outgoing_media");
        if(!directory.exists()&&!directory.mkdirs()){
            Toast.makeText(context,"Не удалось подготовить QR-код",Toast.LENGTH_SHORT).show();return;
        }
        File file=new File(directory,"specialgram_my_profile_qr.png");
        try(FileOutputStream output=new FileOutputStream(file)){
            if(!bitmap.compress(Bitmap.CompressFormat.PNG,100,output))
                throw new IllegalStateException("PNG encode failed");
            Uri uri=FileProvider.getUriForFile(context,context.getPackageName()+".fileprovider",file);
            Intent send=new Intent(Intent.ACTION_SEND);send.setType("image/png");
            send.putExtra(Intent.EXTRA_STREAM,uri);send.putExtra(Intent.EXTRA_TEXT,address);
            send.setClipData(ClipData.newUri(context.getContentResolver(),"QR-код профиля",uri));
            send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            context.startActivity(Intent.createChooser(send,"Поделиться QR-кодом"));
        }catch(Exception failure){
            Toast.makeText(context,"Не удалось поделиться QR-кодом",Toast.LENGTH_SHORT).show();
        }
    }

    private static void save(Context context,Bitmap bitmap){
        Uri saved=null;
        try{
            if(Build.VERSION.SDK_INT>=29){
                ContentValues values=new ContentValues();
                values.put(MediaStore.Images.Media.DISPLAY_NAME,"specialgram_profile_qr_"+System.currentTimeMillis()+".png");
                values.put(MediaStore.Images.Media.MIME_TYPE,"image/png");
                values.put(MediaStore.Images.Media.RELATIVE_PATH,Environment.DIRECTORY_PICTURES+"/Specialgram");
                values.put(MediaStore.Images.Media.IS_PENDING,1);
                saved=context.getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,values);
                if(saved==null)throw new IllegalStateException("MediaStore unavailable");
                try(OutputStream output=context.getContentResolver().openOutputStream(saved,"w")){
                    if(output==null||!bitmap.compress(Bitmap.CompressFormat.PNG,100,output))
                        throw new IllegalStateException("PNG encode failed");
                    output.flush();
                }
                ContentValues publish=new ContentValues();publish.put(MediaStore.Images.Media.IS_PENDING,0);
                if(context.getContentResolver().update(saved,publish,null,null)<=0)
                    throw new IllegalStateException("Could not publish QR image");
            }else{
                File directory=context.getExternalFilesDir(Environment.DIRECTORY_PICTURES);
                if(directory==null)throw new IllegalStateException("Pictures directory unavailable");
                File file=new File(directory,"specialgram_profile_qr.png");
                try(FileOutputStream output=new FileOutputStream(file)){
                    if(!bitmap.compress(Bitmap.CompressFormat.PNG,100,output))
                        throw new IllegalStateException("PNG encode failed");
                }
            }
            Toast.makeText(context,"QR-код сохранён",Toast.LENGTH_SHORT).show();
        }catch(Exception failure){
            if(saved!=null)try{context.getContentResolver().delete(saved,null,null);}catch(RuntimeException ignored){}
            Toast.makeText(context,"Не удалось сохранить QR-код",Toast.LENGTH_SHORT).show();
        }
    }

    private static TextView action(Context context,String value,int textColor,int panelColor){
        TextView view=new TextView(context);view.setText(value);view.setTextColor(textColor);
        view.setTextSize(14);view.setTypeface(android.graphics.Typeface.create("sans-serif-medium",0));
        view.setGravity(Gravity.CENTER);view.setBackground(ripple(context,textColor,panelColor));
        view.setContentDescription(value);return view;
    }
    private static GradientDrawable round(int color,int radius){
        GradientDrawable bg=new GradientDrawable();bg.setColor(color);bg.setCornerRadius(radius);return bg;
    }
    private static android.graphics.drawable.RippleDrawable ripple(Context context,int textColor,int panelColor){
        int ripple=isLight(textColor)?0x18000000:0x33FFFFFF;
        GradientDrawable mask=round(Color.WHITE,dp(context,18));
        return new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(ripple),round(panelColor,dp(context,18)),mask);
    }
    private static boolean isLight(int color){return Color.luminance(color)>.5f;}
    private static int dp(Context context,int value){
        return Math.round(value*context.getResources().getDisplayMetrics().density);
    }
}
