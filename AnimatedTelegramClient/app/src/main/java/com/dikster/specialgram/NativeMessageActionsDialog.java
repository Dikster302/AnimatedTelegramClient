package com.dikster.specialgram;

import android.app.Dialog;
import android.content.Context;
import android.content.ContentValues;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import androidx.core.content.FileProvider;
import java.io.File;
import java.io.FileInputStream;
import java.io.OutputStream;
import android.graphics.Color;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.content.res.ColorStateList;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.List;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Telegram-like dark context menu for message actions. */
public final class NativeMessageActionsDialog {
    public interface Listener {
        void onDismiss();
        void onReply(TgMessage message);
        void onReaction(TgMessage message,String emoji);
        void onForward(TgMessage message,TgChat destination);
        void onPin(TgMessage message);
        void onEdit(TgMessage message,String text);
        void onDelete(TgMessage message,boolean forEveryone);
    }
    private static final String[] REACTIONS={"💔","❤️","👍","👎","🔥","🥰","👏"};
    private static final int SURFACE=0xF5262930, SURFACE_ALT=0xFF30343B, DIVIDER=0x33FFFFFF;
    private NativeMessageActionsDialog() { }

    public static void show(Context context,TgMessage message,List<TgChat> chats,long currentChatId,View anchor,
                            int textColor,int mutedColor,int accentColor,Listener listener) {
        Dialog dialog=new Dialog(context);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        final Runnable[] afterDismiss={null};
        LinearLayout root=vertical(context);
        root.setPadding(0,0,0,0);
        root.setBackgroundColor(Color.TRANSPARENT);
        root.setClipChildren(false);
        root.setClipToPadding(false);

        LinearLayout reactions=new LinearLayout(context);
        reactions.setGravity(Gravity.CENTER);
        reactions.setPadding(dp(context,5),dp(context,2),dp(context,5),dp(context,2));
        reactions.setBackground(background(Color.luminance(textColor)>.5f?0xE62B2D32:0xF0ECEDEF,dp(context,28)));
        LinearLayout.LayoutParams reactionParams=new LinearLayout.LayoutParams(-1,dp(context,46));
        reactionParams.bottomMargin=dp(context,8);
        for(String emoji:REACTIONS){
            TextView chip=label(context,emoji,textColor,20,false);
            chip.setGravity(Gravity.CENTER);
            chip.setMinHeight(dp(context,40));
            chip.setBackgroundColor(Color.TRANSPARENT);
            LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(0,dp(context,40),1f);
            rp.setMargins(dp(context,1),0,dp(context,1),0);
            reactions.addView(chip,rp);
            chip.setOnClickListener(v->{if(listener!=null)listener.onReaction(message,emoji);dialog.dismiss();});
        }
        TextView moreReactions=label(context,"⌄",0xFF292B31,22,true);
        moreReactions.setGravity(Gravity.CENTER);
        moreReactions.setBackground(background(0xFF676A73,dp(context,20)));
        reactions.addView(moreReactions,new LinearLayout.LayoutParams(dp(context,36),dp(context,40)));
        root.addView(reactions,reactionParams);

        LinearLayout menuPanel=vertical(context);
        menuPanel.setPadding(dp(context,7),dp(context,7),dp(context,7),dp(context,7));
        GradientDrawable menuBackground=background(
                Color.luminance(textColor)>.5f?0xF2262930:0xF5F4F5F7,dp(context,18));
        menuBackground.setStroke(dp(context,1),dividerFor(textColor));
        menuPanel.setBackground(menuBackground);
        LinearLayout.LayoutParams menuPanelParams=new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,LinearLayout.LayoutParams.WRAP_CONTENT);
        menuPanelParams.gravity=Gravity.CENTER_HORIZONTAL;
        root.addView(menuPanel,menuPanelParams);
        if(message.getOutgoing()&&message.isRead()){
            String readText="✓✓  прочитано";
            if(message.getDate()>0){
                readText+=" в "+new SimpleDateFormat("HH:mm",Locale.getDefault())
                        .format(new Date(message.getDate()*1000L));
            }
            TextView readStatus=label(context,readText,textColor,14,false);
            readStatus.setGravity(Gravity.CENTER_VERTICAL);
            readStatus.setPadding(dp(context,14),dp(context,10),dp(context,12),dp(context,10));
            menuPanel.addView(readStatus,new LinearLayout.LayoutParams(-1,dp(context,42)));
            View readDivider=new View(context);
            readDivider.setBackgroundColor(dividerFor(textColor));
            menuPanel.addView(readDivider,new LinearLayout.LayoutParams(-1,dp(context,1)));
        }

        addActionRow(context,menuPanel,"↩","Ответить",textColor,"",mutedColor,
                ()->{if(listener!=null)listener.onReply(message);dialog.dismiss();});
        addActionRow(context,menuPanel,"▢","Копировать",textColor,"",mutedColor,()->{
            android.content.ClipboardManager clipboard=(android.content.ClipboardManager)
                    context.getSystemService(Context.CLIPBOARD_SERVICE);
            String body=message.getText()==null?"":message.getText().trim();
            String mediaPath=message.getPhotoPath();
            if(mediaPath==null||mediaPath.trim().isEmpty())mediaPath=message.getVideoPath();
            if(mediaPath==null||mediaPath.trim().isEmpty())mediaPath=message.getMediaPath();
            boolean copied=false;
            try{
                if(clipboard!=null&&!body.isEmpty()){
                    clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Сообщение",body));
                    copied=true;
                }else if(clipboard!=null&&mediaPath!=null&&!mediaPath.trim().isEmpty()
                        &&new File(mediaPath).isFile()){
                    Uri uri=FileProvider.getUriForFile(context,
                            context.getPackageName()+".fileprovider",new File(mediaPath));
                    clipboard.setPrimaryClip(android.content.ClipData.newUri(
                            context.getContentResolver(),"Медиафайл",uri));
                    copied=true;
                }
            }catch(Exception ignored){}
            if(copied)android.widget.Toast.makeText(context,
                    body.isEmpty()?"Медиафайл скопирован":"Текст скопирован",
                    android.widget.Toast.LENGTH_SHORT).show();
            else android.widget.Toast.makeText(context,"Не удалось скопировать содержимое",
                    android.widget.Toast.LENGTH_SHORT).show();
            dialog.dismiss();
        });
        addActionRow(context,menuPanel,"➦","Переслать",textColor,"",mutedColor,
                ()->{afterDismiss[0]=()->showForward(context,message,chats,currentChatId,textColor,mutedColor,accentColor,listener);dialog.dismiss();});
        if(message.isPinned()){
            addActionRow(context,menuPanel,"⚑","Открепить",textColor,"",mutedColor,
                    ()->{if(listener!=null)listener.onPin(message);dialog.dismiss();});
        }else{
            addActionRow(context,menuPanel,"⚑","Закрепить",textColor,"",mutedColor,
                    ()->{if(listener!=null)listener.onPin(message);dialog.dismiss();});
        }
        if(message.getOutgoing()&&canEditMessage(message)){
            addActionRow(context,menuPanel,"✎",isCaptionMessage(message)?"Изменить подпись":"Изменить",
                    textColor,"",mutedColor,()->{
                        afterDismiss[0]=()->showEdit(context,message,textColor,mutedColor,accentColor,listener);
                        dialog.dismiss();
                    });
        }
        boolean deleteForEveryone=message.getOutgoing();
        if(!deleteForEveryone&&chats!=null)for(TgChat item:chats){
            if(item!=null&&item.getId()==currentChatId&&item.isPrivateChat()){deleteForEveryone=true;break;}
        }
        final boolean canDeleteForEveryone=deleteForEveryone;
        addActionRow(context,menuPanel,"⌫","Удалить",textColor,"",mutedColor,()->{
            CheckBox revoke=new CheckBox(context);
            revoke.setText("Удалить также для собеседника");
            revoke.setTextColor(textColor);
            revoke.setButtonTintList(ColorStateList.valueOf(accentColor));
            revoke.setChecked(canDeleteForEveryone);
            revoke.setEnabled(canDeleteForEveryone);
            LinearLayout content=vertical(context);
            content.setPadding(dp(context,22),dp(context,8),dp(context,22),dp(context,4));
            content.addView(label(context,"Удалить это сообщение?",textColor,16,true));
            if(canDeleteForEveryone)content.addView(revoke);
            new android.app.AlertDialog.Builder(context)
                    .setView(content)
                    .setNegativeButton("Отмена",(d,w)->{})
                    .setPositiveButton("Удалить",(d,w)->{
                        if(listener!=null)listener.onDelete(message,
                                canDeleteForEveryone&&revoke.isChecked());
                    }).show();
            dialog.dismiss();
        });
        dialog.setContentView(root);
        dialog.setCancelable(true);
        dialog.setOnDismissListener(d->{
            if(listener!=null)listener.onDismiss();
            if(afterDismiss[0]!=null)afterDismiss[0].run();
        });
        showAnchored(dialog,context,anchor);
    }

    private static void showForward(Context context,TgMessage message,List<TgChat> chats,
                                    long currentChatId,int textColor,int mutedColor,int accentColor,Listener listener){
        LinearLayout root=vertical(context);root.setPadding(dp(context,16),dp(context,10),dp(context,16),dp(context,12));
        root.setBackground(background(surfaceFor(textColor),dp(context,20)));
        LinearLayout top=new LinearLayout(context);top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(label(context,"Переслать сообщение",textColor,17,true),
                new LinearLayout.LayoutParams(0,dp(context,42),1f));
        TextView close=label(context,"×",mutedColor,26,false);close.setGravity(Gravity.CENTER);
        close.setContentDescription("Закрыть пересылку");
        close.setBackground(SpecialgramUi.ripple(context,dividerFor(textColor),Color.TRANSPARENT,20f));
        top.addView(close,new LinearLayout.LayoutParams(dp(context,48),dp(context,48)));root.addView(top);
        TextView preview=label(context,message.getText(),mutedColor,13,false);
        preview.setMaxLines(2);preview.setEllipsize(android.text.TextUtils.TruncateAt.END);
        preview.setPadding(0,dp(context,4),0,dp(context,10));root.addView(preview);
        ScrollView scroll=new ScrollView(context);LinearLayout rows=vertical(context);
        if(chats!=null)for(TgChat chat:chats){
            if(chat==null||chat.getId()==currentChatId)continue;
            LinearLayout row=new LinearLayout(context);row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(context,4),dp(context,8),dp(context,4),dp(context,8));
            row.setMinimumHeight(dp(context,56));
            row.setBackground(SpecialgramUi.ripple(context,dividerFor(textColor),Color.TRANSPARENT,8f));
            NativeAvatarView avatar=new NativeAvatarView(context,chat.getAvatarPath(),first(chat.getTitle()),
                    chat.getId(),40,false,chat.getHasStory(),!chat.getHasUnviewedStory(),altSurfaceFor(textColor));
            row.addView(avatar,new LinearLayout.LayoutParams(dp(context,40),dp(context,40)));
            LinearLayout labels=vertical(context);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1f);
            lp.leftMargin=dp(context,11);labels.addView(label(context,chat.getTitle(),textColor,14,true));
            labels.addView(label(context,chat.getKind(),mutedColor,11,false));row.addView(labels,lp);
            row.setOnClickListener(v->{Dialog current=(Dialog)v.getTag();if(current!=null)current.dismiss();
                if(listener!=null)listener.onForward(message,chat);});
            rows.addView(row);View divider=new View(context);divider.setBackgroundColor(dividerFor(textColor));
            rows.addView(divider,new LinearLayout.LayoutParams(-1,dp(context,1)));
        }
        scroll.addView(rows);root.addView(scroll,new LinearLayout.LayoutParams(-1,dp(context,330)));
        Dialog dialog=new Dialog(context);dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(root);dialog.setCancelable(true);close.setOnClickListener(v->dialog.dismiss());
        for(int i=0;i<rows.getChildCount();i++)rows.getChildAt(i).setTag(dialog);
        showCentered(dialog,context,dp(context,360));
    }

    private static boolean isCaptionMessage(TgMessage message){
        if(message==null)return false;
        String kind=message.getMediaKind()==null?"":message.getMediaKind();
        return "photo".equals(kind)||"video".equals(kind)||"document".equals(kind)
                ||"audio".equals(kind)||"animation".equals(kind)||"gif".equals(kind);
    }

    private static String editableCaption(TgMessage message){
        if(message==null||message.getText()==null)return "";
        String value=message.getText();
        String kind=message.getMediaKind()==null?"":message.getMediaKind();
        if("photo".equals(kind)&&"📷 Фото".equals(value))return "";
        if("document".equals(kind)){
            String name=message.getMediaName()==null||message.getMediaName().trim().isEmpty()
                    ?"Файл":message.getMediaName();
            if(value.equals("📎 "+name))return "";
        }
        if("video".equals(kind)&&value.startsWith("🎥 Видео · "))return "";
        if("animation".equals(kind)&&"GIF".equals(value))return "";
        if("audio".equals(kind)&&value.startsWith("🎵 "))return "";
        return value;
    }

    private static boolean canEditMessage(TgMessage message){
        if(message==null||!message.getOutgoing())return false;
        String kind=message.getMediaKind()==null?"":message.getMediaKind();
        if(kind.isEmpty()||"text".equals(kind)||"none".equals(kind))return true;
        return isCaptionMessage(message);
    }

    private static void showEdit(Context context,TgMessage message,int textColor,int mutedColor,
                                 int accentColor,Listener listener){
        boolean captionEdit=isCaptionMessage(message);
        LinearLayout root=vertical(context);root.setPadding(dp(context,16),dp(context,10),dp(context,16),dp(context,14));
        root.setBackground(background(surfaceFor(textColor),dp(context,20)));
        LinearLayout top=new LinearLayout(context);top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(label(context,captionEdit?"Изменить подпись":"Изменить сообщение",textColor,17,true),new LinearLayout.LayoutParams(0,dp(context,42),1f));
        TextView close=label(context,"×",mutedColor,26,false);close.setGravity(Gravity.CENTER);
        close.setContentDescription("Закрыть редактирование");
        close.setBackground(SpecialgramUi.ripple(context,dividerFor(textColor),Color.TRANSPARENT,20f));
        top.addView(close,new LinearLayout.LayoutParams(dp(context,48),dp(context,48)));root.addView(top);
        EditText input=new EditText(context);input.setText(editableCaption(message));input.setTextColor(textColor);
        input.setTextSize(15);input.setMinLines(2);input.setMaxLines(6);input.setSelection(input.length());
        input.setHintTextColor(mutedColor);input.setHint(captionEdit?"Подпись к медиафайлу":"Текст сообщения");input.setPadding(dp(context,12),dp(context,10),dp(context,12),dp(context,10));
        input.setBackground(background(altSurfaceFor(textColor),dp(context,12)));root.addView(input,new LinearLayout.LayoutParams(-1,-2));
        LinearLayout buttons=new LinearLayout(context);buttons.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);
        TextView cancel=label(context,"Отмена",mutedColor,14,true);cancel.setGravity(Gravity.CENTER);
        cancel.setPadding(dp(context,14),dp(context,12),dp(context,14),dp(context,8));
        cancel.setMinimumHeight(dp(context,48));
        cancel.setBackground(SpecialgramUi.ripple(context,dividerFor(textColor),Color.TRANSPARENT,12f));
        TextView save=label(context,"Сохранить",accentColor,14,true);save.setGravity(Gravity.CENTER);
        save.setPadding(dp(context,14),dp(context,12),dp(context,8),dp(context,8));
        save.setMinimumHeight(dp(context,48));
        save.setBackground(SpecialgramUi.ripple(context,dividerFor(textColor),Color.TRANSPARENT,12f));
        buttons.addView(cancel);buttons.addView(save);root.addView(buttons);
        Dialog dialog=new Dialog(context);dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(root);dialog.setCancelable(true);
        close.setOnClickListener(v->dialog.dismiss());cancel.setOnClickListener(v->dialog.dismiss());
        save.setOnClickListener(v->{if(listener!=null)listener.onEdit(message,input.getText().toString());dialog.dismiss();});
        showCentered(dialog,context,dp(context,360));
        Window editWindow=dialog.getWindow();
        if(editWindow!=null)editWindow.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                |WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        input.requestFocus();
    }

    private static String mediaPath(TgMessage message){
        String kind=message.getMediaKind()==null?"":message.getMediaKind();
        if("photo".equals(kind)&&message.getPhotoPath()!=null&&!message.getPhotoPath().isEmpty())
            return message.getPhotoPath();
        if(message.getVideoPath()!=null&&!message.getVideoPath().isEmpty())
            return message.getVideoPath();
        return message.getMediaPath()==null?"":message.getMediaPath();
    }

    private static String mediaMime(TgMessage message,String path){
        String mime=message.getMediaMimeType();
        if(mime!=null&&!mime.trim().isEmpty()
                &&!"application/octet-stream".equalsIgnoreCase(mime.trim()))return mime;
        String lower=path.toLowerCase(java.util.Locale.US);
        if(lower.endsWith(".ogg")||lower.endsWith(".opus"))return "audio/ogg";
        if(lower.endsWith(".mp3"))return "audio/mpeg";
        if(lower.endsWith(".m4a"))return "audio/mp4";
        if(lower.endsWith(".wav"))return "audio/wav";
        if(lower.endsWith(".flac"))return "audio/flac";
        if(lower.endsWith(".webm"))return "video/webm";
        if(lower.endsWith(".mp4"))return "video/mp4";
        if(lower.endsWith(".m4v"))return "video/x-m4v";
        if(lower.endsWith(".mov"))return "video/quicktime";
        if(lower.endsWith(".mkv"))return "video/x-matroska";
        if(lower.endsWith(".jpg")||lower.endsWith(".jpeg"))return "image/jpeg";
        if(lower.endsWith(".png"))return "image/png";
        if(lower.endsWith(".webp"))return "image/webp";
        if(lower.endsWith(".gif"))return "image/gif";
        if(lower.endsWith(".heic")||lower.endsWith(".heif"))return "image/heic";
        return "application/octet-stream";
    }

    private static void shareMedia(Context context,TgMessage message,String path){
        try{
            File file=new File(path);
            Uri uri=FileProvider.getUriForFile(context,context.getPackageName()+".fileprovider",file);
            android.content.Intent intent=new android.content.Intent(android.content.Intent.ACTION_SEND);
            intent.setType(mediaMime(message,path));
            intent.putExtra(android.content.Intent.EXTRA_STREAM,uri);
            intent.setClipData(android.content.ClipData.newUri(context.getContentResolver(),"Медиафайл",uri));
            intent.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
            context.startActivity(android.content.Intent.createChooser(intent,"Поделиться файлом"));
        }catch(Exception error){
            android.widget.Toast.makeText(context,"Не удалось поделиться файлом",android.widget.Toast.LENGTH_SHORT).show();
        }
    }

    private static void saveMediaToDownloads(Context context,TgMessage message,String path){
        Uri inserted=null;
        try{
            File source=new File(path);
            String name=source.getName().isEmpty()?"specialgram_media":source.getName();
            String mime=mediaMime(message,path);
            if(Build.VERSION.SDK_INT>=Build.VERSION_CODES.Q){
                ContentValues values=new ContentValues();
                values.put(MediaStore.Downloads.DISPLAY_NAME,name);
                values.put(MediaStore.Downloads.MIME_TYPE,mime);
                values.put(MediaStore.Downloads.RELATIVE_PATH,Environment.DIRECTORY_DOWNLOADS+"/Specialgram");
                values.put(MediaStore.Downloads.IS_PENDING,1);
                inserted=context.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,values);
                if(inserted==null)throw new IllegalStateException("Downloads insert failed");
                try(FileInputStream input=new FileInputStream(source);
                    OutputStream output=context.getContentResolver().openOutputStream(inserted)){
                    if(output==null)throw new IllegalStateException("Downloads stream unavailable");
                    byte[] buffer=new byte[8192];int count;
                    while((count=input.read(buffer))!=-1)output.write(buffer,0,count);
                }
                ContentValues ready=new ContentValues();ready.put(MediaStore.Downloads.IS_PENDING,0);
                context.getContentResolver().update(inserted,ready,null,null);
            }else{
                File directory=new File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS),"Specialgram");
                if(!directory.exists()&&!directory.mkdirs())throw new IllegalStateException("Cannot create downloads directory");
                File destination=new File(directory,name);
                try(FileInputStream input=new FileInputStream(source);
                    java.io.FileOutputStream output=new java.io.FileOutputStream(destination)){
                    byte[] buffer=new byte[8192];int count;
                    while((count=input.read(buffer))!=-1)output.write(buffer,0,count);
                }
            }
            android.widget.Toast.makeText(context,"Файл сохранён в Загрузки/Specialgram",android.widget.Toast.LENGTH_SHORT).show();
        }catch(Exception error){
            if(inserted!=null)try{context.getContentResolver().delete(inserted,null,null);}catch(Exception ignored){}
            android.widget.Toast.makeText(context,"Не удалось сохранить файл",android.widget.Toast.LENGTH_SHORT).show();
        }
    }

    private static void addActionChip(Context context,LinearLayout parent,String glyph,String title,
                                       int color,int textColor,Runnable action){
        LinearLayout item=vertical(context);
        item.setGravity(Gravity.CENTER);
        item.setMinimumHeight(dp(context,64));
        item.setPadding(dp(context,2),dp(context,3),dp(context,2),dp(context,3));
        item.setFocusable(true);item.setClickable(true);
        item.setBackground(SpecialgramUi.ripple(context,dividerFor(textColor),altSurfaceFor(textColor),16f));
        TextView icon=label(context,glyph,color,19,true);icon.setGravity(Gravity.CENTER);
        item.addView(icon,new LinearLayout.LayoutParams(-1,dp(context,27)));
        TextView caption=label(context,title,color,10,true);caption.setGravity(Gravity.CENTER);
        item.addView(caption,new LinearLayout.LayoutParams(-1,dp(context,22)));
        item.setContentDescription(title);
        item.setOnClickListener(v->{if(action!=null)action.run();});
        LinearLayout.LayoutParams itemParams=new LinearLayout.LayoutParams(0,dp(context,64),1f);
        itemParams.setMargins(dp(context,4),dp(context,2),dp(context,4),dp(context,2));
        parent.addView(item,itemParams);
    }

    private static void addActionRow(Context context,LinearLayout parent,String glyph,String title,
                                     int color,String trailingGlyph,int trailingColor,Runnable action){
        LinearLayout row=new LinearLayout(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(context,14),0,dp(context,12),0);
        row.setMinimumHeight(dp(context,54));
        row.setFocusable(true);row.setClickable(true);
        row.setBackground(SpecialgramUi.ripple(context,dividerFor(color),altSurfaceFor(color),10f));
        ActionGlyphView icon=new ActionGlyphView(context,glyph,color);
        row.addView(icon,new LinearLayout.LayoutParams(dp(context,32),dp(context,40)));
        TextView caption=label(context,title,color,16,false);
        row.addView(caption,new LinearLayout.LayoutParams(0,dp(context,40),1f));
        TextView arrow=label(context,trailingGlyph,trailingColor,22,false);arrow.setGravity(Gravity.CENTER);
        row.addView(arrow,new LinearLayout.LayoutParams(dp(context,24),dp(context,40)));
        row.setOnClickListener(v->{if(action!=null)action.run();});
        LinearLayout.LayoutParams rowParams=new LinearLayout.LayoutParams(-1,dp(context,54));
        rowParams.setMargins(0,0,0,0);
        parent.addView(row,rowParams);
    }

    private static final class ActionGlyphView extends View{
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final String kind;
        private int color;
        ActionGlyphView(Context context,String kind,int color){
            super(context);this.kind=kind;this.color=color;
            setContentDescription(kind);
        }
        @Override protected void onDraw(Canvas canvas){
            super.onDraw(canvas);
            float d=getResources().getDisplayMetrics().density;
            float cx=getWidth()/2f,cy=getHeight()/2f;
            paint.setColor(color);paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2f*d);paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            Path path=new Path();
            if("↩".equals(kind)){
                path.moveTo(cx-2*d,cy-7*d);path.lineTo(cx-9*d,cy);
                path.lineTo(cx-2*d,cy+7*d);canvas.drawPath(path,paint);
                canvas.drawLine(cx-9*d,cy,cx+3*d,cy,paint);
                canvas.drawArc(cx-3*d,cy-1*d,cx+9*d,cy+12*d,180f,90f,false,paint);
            }else if("▢".equals(kind)){
                RectF back=new RectF(cx-4*d,cy-7*d,cx+8*d,cy+7*d);
                RectF front=new RectF(cx-8*d,cy-3*d,cx+4*d,cy+11*d);
                canvas.drawRoundRect(back,1.5f*d,1.5f*d,paint);
                canvas.drawRoundRect(front,1.5f*d,1.5f*d,paint);
            }else if("➦".equals(kind)){
                path.moveTo(cx-9*d,cy+7*d);
                path.lineTo(cx-9*d,cy+2*d);
                path.quadTo(cx-9*d,cy-2*d,cx-4*d,cy-2*d);
                path.lineTo(cx+7*d,cy-2*d);
                canvas.drawPath(path,paint);
                path.moveTo(cx+1*d,cy-9*d);path.lineTo(cx+9*d,cy-2*d);
                path.lineTo(cx+1*d,cy+5*d);canvas.drawPath(path,paint);
            }else if("⚑".equals(kind)){
                path.moveTo(cx,cy+10*d);path.lineTo(cx,cy-2*d);
                path.lineTo(cx-5*d,cy-8*d);
                path.quadTo(cx-8*d,cy-11*d,cx-6*d,cy-13*d);
                path.quadTo(cx-4*d,cy-15*d,cx-1*d,cy-11*d);
                path.quadTo(cx+2*d,cy-16*d,cx+5*d,cy-12*d);
                path.quadTo(cx+8*d,cy-9*d,cx+4*d,cy-5*d);
                path.lineTo(cx+2*d,cy-2*d);path.lineTo(cx+2*d,cy+10*d);
                canvas.drawPath(path,paint);
                canvas.drawLine(cx-4*d,cy+10*d,cx+6*d,cy+10*d,paint);
            }else if("✎".equals(kind)){
                path.moveTo(cx-7*d,cy+7*d);path.lineTo(cx+5*d,cy-5*d);
                path.lineTo(cx+8*d,cy-2*d);path.lineTo(cx-4*d,cy+10*d);
                path.close();canvas.drawPath(path,paint);
                canvas.drawLine(cx+3*d,cy-7*d,cx+7*d,cy-3*d,paint);
                canvas.drawLine(cx-8*d,cy+11*d,cx-3*d,cy+10*d,paint);
            }else if("⌫".equals(kind)){
                Path bin=new Path();
                bin.moveTo(cx-7*d,cy-5*d);bin.lineTo(cx-5*d,cy+9*d);
                bin.quadTo(cx,cy+11*d,cx+5*d,cy+9*d);bin.lineTo(cx+7*d,cy-5*d);
                canvas.drawPath(bin,paint);
                canvas.drawLine(cx-10*d,cy-8*d,cx+10*d,cy-8*d,paint);
                canvas.drawLine(cx-3*d,cy-11*d,cx+3*d,cy-11*d,paint);
                canvas.drawLine(cx-2*d,cy-1*d,cx-1*d,cy+6*d,paint);
                canvas.drawLine(cx+2*d,cy-1*d,cx+1*d,cy+6*d,paint);
            }
        }
    }

    private static int mutedFor(int color){
        return color==0xFFFF6478?0xFFFF8B9A:0xFF9AA6B2;
    }

    private static void showAnchored(Dialog dialog,Context context,View anchor){
        dialog.show();
        Window window=dialog.getWindow();
        if(window==null)return;
        window.setBackgroundDrawableResource(android.R.color.transparent);
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        WindowManager.LayoutParams params=window.getAttributes();
        if(Build.VERSION.SDK_INT>=Build.VERSION_CODES.S){
            window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
            params.setBlurBehindRadius(dp(context,22));
        }
        params.dimAmount=.10f;
        int screenWidth=context.getResources().getDisplayMetrics().widthPixels;
        int screenHeight=context.getResources().getDisplayMetrics().heightPixels;
        int width=Math.min(dp(context,300),screenWidth-dp(context,24));
        int[] location=new int[2];
        if(anchor!=null)anchor.getLocationOnScreen(location);
        int x=anchor==null?(screenWidth-width)/2:Math.max(dp(context,12),Math.min(screenWidth-width-dp(context,12),location[0]+anchor.getWidth()/2-width/2));
        int estimatedHeight=dp(context,390);
        int y=anchor==null?(screenHeight-estimatedHeight)/2:location[1]+anchor.getHeight()/2;
        if(y+estimatedHeight>screenHeight-dp(context,24))y=Math.max(dp(context,24),location[1]-estimatedHeight);
        y=Math.max(dp(context,24),Math.min(screenHeight-estimatedHeight-dp(context,24),y));
        params.width=width;
        params.height=WindowManager.LayoutParams.WRAP_CONTENT;
        params.gravity=Gravity.TOP|Gravity.LEFT;
        params.x=x;params.y=y;
        window.setAttributes(params);
        window.setLayout(width,WindowManager.LayoutParams.WRAP_CONTENT);
        com.dikster.specialgram.anim.SpecialgramAnimations.animateDialogIn(window.getDecorView());
    }

    private static void showBottom(Dialog dialog,Context context){
        dialog.show();
        Window window=dialog.getWindow();
        if(window==null)return;
        window.setBackgroundDrawableResource(android.R.color.transparent);
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        WindowManager.LayoutParams params=window.getAttributes();
        params.dimAmount=.30f;
        params.width=WindowManager.LayoutParams.MATCH_PARENT;
        params.height=WindowManager.LayoutParams.WRAP_CONTENT;
        params.gravity=Gravity.BOTTOM;
        window.setAttributes(params);
        window.setLayout(WindowManager.LayoutParams.MATCH_PARENT,WindowManager.LayoutParams.WRAP_CONTENT);
        com.dikster.specialgram.anim.SpecialgramAnimations.animateDialogIn(window.getDecorView());
    }

    private static void showCentered(Dialog dialog,Context context,int maxWidth){
        dialog.show();Window window=dialog.getWindow();if(window==null)return;
        window.setBackgroundDrawableResource(android.R.color.transparent);
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        WindowManager.LayoutParams params=window.getAttributes();params.dimAmount=.42f;
        params.width=Math.min(maxWidth,context.getResources().getDisplayMetrics().widthPixels-dp(context,32));
        params.height=WindowManager.LayoutParams.WRAP_CONTENT;params.gravity=Gravity.CENTER;
        window.setAttributes(params);window.setLayout(params.width,params.height);
        com.dikster.specialgram.anim.SpecialgramAnimations.animateDialogIn(window.getDecorView());
    }
    private static void addAction(Context context,LinearLayout parent,String title,Runnable action,int color,int textColor){
        TextView item=label(context,title,color,15,true);item.setGravity(Gravity.CENTER_VERTICAL);
        item.setPadding(dp(context,6),dp(context,12),dp(context,6),dp(context,12));
        item.setMinimumHeight(dp(context,48));
        item.setFocusable(true);item.setClickable(true);
        item.setBackground(SpecialgramUi.ripple(context,dividerFor(textColor),Color.TRANSPARENT,8f));
        item.setOnClickListener(v->{if(action!=null)action.run();});
        parent.addView(item,new LinearLayout.LayoutParams(-1,-2));
        View divider=new View(context);divider.setBackgroundColor(dividerFor(textColor));
        parent.addView(divider,new LinearLayout.LayoutParams(-1,dp(context,1)));
    }
    private static int surfaceFor(int textColor){
        return Color.luminance(textColor)>.5f?SURFACE:0xFFF4F5F7;
    }
    private static int altSurfaceFor(int textColor){
        return Color.luminance(textColor)>.5f?SURFACE_ALT:0xFFE9EAEC;
    }
    private static int dividerFor(int textColor){
        return Color.luminance(textColor)>.5f?0x33FFFFFF:0x22000000;
    }
    private static GradientDrawable background(int color,int radius){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(radius);return d;
    }
    private static LinearLayout vertical(Context c){LinearLayout v=new LinearLayout(c);v.setOrientation(LinearLayout.VERTICAL);return v;}
    private static TextView label(Context c,String value,int color,int size,boolean bold){
        TextView v=new TextView(c);v.setText(value==null?"":value);v.setTextColor(color);v.setTextSize(size);
        v.setIncludeFontPadding(false);
        if(bold)v.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));return v;
    }
    private static LinearLayout.LayoutParams wrap(){return new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,LinearLayout.LayoutParams.WRAP_CONTENT);}
    private static String first(String s){return s==null||s.isEmpty()?"?":s.substring(0,1).toUpperCase();}
    private static int dp(Context c,int value){return Math.round(value*c.getResources().getDisplayMetrics().density);}
}
