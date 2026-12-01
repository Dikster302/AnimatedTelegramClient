package com.dikster.specialgram;

import android.app.Activity;
import android.app.Dialog;
import android.content.ContentUris;
import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Locale;
import java.util.LinkedHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** In-app media and document browser. It never launches Android's file picker. */
public final class NativeAttachmentPickerDialog {
    public interface Callback {
        void onSelected(Uri uri, String kind, String mimeType, String displayName);
    }

    private static final int TAB_PHOTOS=0, TAB_VIDEOS=1, TAB_MUSIC=2, TAB_FILES=3;
    private static final ExecutorService THUMBNAILS=Executors.newFixedThreadPool(2);
    private static final ExecutorService QUERIES=Executors.newSingleThreadExecutor();
    private final Activity activity;
    private final int accent, text, muted, panel, panelLight;
    private final Callback callback;
    private final ArrayList<Item> items=new ArrayList<>();
    private final LinkedHashMap<String,Item> selectedItems=new LinkedHashMap<>();
    private Dialog dialog;
    private GridView grid;
    private LinearLayout tabs;
    private TextView empty;
    private TextView sendSelected;
    private int selectedTab;
    private String filterKind="";
    private boolean singleSelection;

    private static final class Item {
        Uri uri; String name,mime,kind; long size,date;
        Item(Uri uri,String name,String mime,String kind,long size,long date){
            this.uri=uri;this.name=name;this.mime=mime;this.kind=kind;this.size=size;this.date=date;
        }
    }

    private NativeAttachmentPickerDialog(Activity activity,int panel,int panelLight,int text,int muted,int accent,Callback callback){
        this.activity=activity;this.accent=accent;this.callback=callback;
        this.text=text;this.muted=muted;this.panel=panel;this.panelLight=panelLight;
    }

    public static void show(Activity activity,int accent,Callback callback){
        if(activity==null||activity.isFinishing()||activity.isDestroyed()||callback==null)return;
        new NativeAttachmentPickerDialog(activity,0xFF17212B,0xFF22303D,Color.WHITE,0xFF9BA8B5,accent,callback).open();
    }

    public static void show(Activity activity,int accent,String initialKind,Callback callback){
        if(activity==null||activity.isFinishing()||activity.isDestroyed()||callback==null)return;
        NativeAttachmentPickerDialog picker=new NativeAttachmentPickerDialog(activity,0xFF17212B,0xFF22303D,Color.WHITE,0xFF9BA8B5,accent,callback);
        picker.filterKind=initialKind==null?"":initialKind;
        picker.selectedTab="video".equals(initialKind)?TAB_VIDEOS:
                "audio".equals(initialKind)?TAB_MUSIC:
                "document".equals(initialKind)||"sticker".equals(initialKind)?TAB_FILES:TAB_PHOTOS;
        picker.open();
    }

    public static void show(Activity activity,int panel,int panelLight,int text,int muted,int accent,
                             String initialKind,Callback callback){
        if(activity==null||activity.isFinishing()||activity.isDestroyed()||callback==null)return;
        NativeAttachmentPickerDialog picker=new NativeAttachmentPickerDialog(activity,panel,panelLight,text,muted,accent,callback);
        picker.filterKind=initialKind==null?"":initialKind;
        picker.selectedTab="video".equals(initialKind)?TAB_VIDEOS:
                "audio".equals(initialKind)?TAB_MUSIC:
                "document".equals(initialKind)||"sticker".equals(initialKind)?TAB_FILES:TAB_PHOTOS;
        picker.open();
    }

    public static void showSinglePhoto(Activity activity,int panel,int panelLight,int text,int muted,int accent,Callback callback){
        if(activity==null||activity.isFinishing()||activity.isDestroyed()||callback==null)return;
        NativeAttachmentPickerDialog picker=new NativeAttachmentPickerDialog(activity,panel,panelLight,text,muted,accent,callback);
        picker.filterKind="photo";
        picker.selectedTab=TAB_PHOTOS;
        picker.singleSelection=true;
        picker.open();
    }

    private void open(){
        dialog=new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout root=new LinearLayout(activity);root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16),dp(12),dp(16),dp(10));root.setBackground(round(panel,dp(22)));
        LinearLayout header=new LinearLayout(activity);header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title=label(singleSelection?"Выбрать фотографию":"Прикрепить",19,true);header.addView(title,new LinearLayout.LayoutParams(0,dp(42),1));
        TextView close=label("✕",20,false);close.setGravity(Gravity.CENTER);
        header.addView(close,new LinearLayout.LayoutParams(dp(42),dp(42)));
        close.setOnClickListener(v->dialog.dismiss());root.addView(header);
        tabs=new LinearLayout(activity);tabs.setGravity(Gravity.CENTER_VERTICAL);
        String[] names={"Фото","Видео","Музыка","Файлы"};
        for(int i=0;i<names.length;i++){
            final int tab=i;TextView chip=label(names[i],13,true);chip.setGravity(Gravity.CENTER);
            chip.setPadding(dp(10),0,dp(10),0);chip.setMinHeight(dp(38));
            LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(0,dp(38),1);
            cp.setMargins(dp(2),dp(5),dp(2),dp(8));tabs.addView(chip,cp);
            chip.setOnClickListener(v->{selectedTab=tab;filterKind="";updateSelectionAction();load();});
        }
        if(singleSelection)tabs.setVisibility(View.GONE);
        root.addView(tabs);
        FrameLayout content=new FrameLayout(activity);
        grid=new GridView(activity);grid.setNumColumns(selectedTab==TAB_PHOTOS||selectedTab==TAB_VIDEOS?3:1);grid.setHorizontalSpacing(dp(5));
        grid.setVerticalSpacing(dp(7));grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setSelector(android.R.color.transparent);grid.setPadding(0,dp(4),0,dp(8));
        content.addView(grid,new FrameLayout.LayoutParams(-1,-1));
        empty=label("Загружаем файлы…",14,false);empty.setGravity(Gravity.CENTER);
        content.addView(empty,new FrameLayout.LayoutParams(-1,-1));root.addView(content,new LinearLayout.LayoutParams(-1,0,1));
        sendSelected=label("Отправить",15,true);sendSelected.setGravity(Gravity.CENTER);
        sendSelected.setBackground(round(accent,dp(22)));sendSelected.setTextColor(Color.WHITE);
        LinearLayout.LayoutParams sendParams=new LinearLayout.LayoutParams(-1,dp(46));
        sendParams.topMargin=dp(8);sendSelected.setVisibility(View.GONE);root.addView(sendSelected,sendParams);
        sendSelected.setOnClickListener(v->{
            if(callback!=null&&!selectedItems.isEmpty()){
                ArrayList<Item> chosen=new ArrayList<>(selectedItems.values());
                dialog.dismiss();
                for(Item item:chosen)callback.onSelected(item.uri,item.kind,item.mime,item.name);
            }
        });
        dialog.setContentView(root);dialog.setCancelable(true);
        Window window=dialog.getWindow();if(window!=null)window.setBackgroundDrawableResource(android.R.color.transparent);
        dialog.show();
        if(window!=null){window.setBackgroundDrawableResource(android.R.color.transparent);
            window.setLayout(WindowManager.LayoutParams.MATCH_PARENT,Math.min(activity.getResources().getDisplayMetrics().heightPixels-dp(72),dp(650)));
            window.setGravity(Gravity.BOTTOM);window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams p=window.getAttributes();p.dimAmount=.42f;window.setAttributes(p);}
        load();
    }

    private void load(){
        if(dialog==null||!dialog.isShowing())return;
        items.clear();empty.setVisibility(View.VISIBLE);empty.setText("Загружаем файлы…");
        grid.setAdapter(null);
        grid.setNumColumns(selectedTab==TAB_PHOTOS||selectedTab==TAB_VIDEOS?3:1);
        updateTabs();
        final int requestedTab=selectedTab;
        final String requestedFilter=filterKind;
        QUERIES.execute(()->{
            ArrayList<Item> loaded=new ArrayList<>();
            String failure=null;
            try{
                if(requestedTab==TAB_PHOTOS)queryCollection(loaded,MediaStore.Images.Media.EXTERNAL_CONTENT_URI,"image",null);
                else if(requestedTab==TAB_VIDEOS)queryCollection(loaded,MediaStore.Video.Media.EXTERNAL_CONTENT_URI,"video",null);
                else if(requestedTab==TAB_MUSIC)queryCollection(loaded,MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,"audio",null);
                else{
                    if("sticker".equals(requestedFilter))
                        queryCollection(loaded,MediaStore.Images.Media.EXTERNAL_CONTENT_URI,"image",null);
                    queryDocuments(loaded);
                }
                if(!requestedFilter.isEmpty()){
                    ArrayList<Item> filtered=new ArrayList<>();
                    for(Item item:loaded){
                        String lower=item.mime.toLowerCase(Locale.US);
                        boolean match="sticker".equals(requestedFilter)?lower.contains("webp"):
                                "gif".equals(requestedFilter)?lower.equals("image/gif"):
                                "photo".equals(requestedFilter)?"image".equals(item.kind):
                                requestedFilter.equals(item.kind);
                        if(match)filtered.add(item);
                    }
                    loaded=filtered;
                }
            }catch(SecurityException denied){failure="Нет доступа к этой категории. Разрешите доступ к медиатеке Specialgram.";}
            catch(Exception error){failure="Не удалось прочитать файлы";}
            final String errorMessage=failure;
            final ArrayList<Item> result=loaded;
            activity.runOnUiThread(()->{
                if(dialog==null||!dialog.isShowing()||selectedTab!=requestedTab||!filterKind.equals(requestedFilter))return;
                items.clear();items.addAll(result);
                if(errorMessage!=null){empty.setText(errorMessage);empty.setVisibility(View.VISIBLE);return;}
                if(items.isEmpty()){
                    empty.setText(requestedTab==TAB_PHOTOS?"Фотографий пока нет":
                            requestedTab==TAB_VIDEOS?"Видео пока нет":
                            requestedTab==TAB_MUSIC?"Музыкальных файлов пока нет":"Документы не найдены");
                    empty.setVisibility(View.VISIBLE);
                }else{empty.setVisibility(View.GONE);grid.setAdapter(new ItemsAdapter());}
            });
        });
    }

    private void queryCollection(ArrayList<Item> destination,Uri collection,String kind,String selection) {
        String[] projection={MediaStore.MediaColumns._ID,MediaStore.MediaColumns.DISPLAY_NAME,
                MediaStore.MediaColumns.MIME_TYPE,MediaStore.MediaColumns.SIZE,MediaStore.MediaColumns.DATE_ADDED};
        try(Cursor cursor=activity.getContentResolver().query(collection,projection,selection,null,
                MediaStore.MediaColumns.DATE_ADDED+" DESC")){
            if(cursor==null)return;
            int id=cursor.getColumnIndex(MediaStore.MediaColumns._ID),name=cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME),
                    mime=cursor.getColumnIndex(MediaStore.MediaColumns.MIME_TYPE),size=cursor.getColumnIndex(MediaStore.MediaColumns.SIZE),
                    date=cursor.getColumnIndex(MediaStore.MediaColumns.DATE_ADDED);
            while(cursor.moveToNext()){
                long fileId=cursor.getLong(id);String filename=cursor.getString(name);
                String type=mime>=0?cursor.getString(mime):null;if(type==null)type="application/octet-stream";
                Uri uri=ContentUris.withAppendedId(collection,fileId);
                destination.add(new Item(uri,filename==null?"Файл":filename,type,kind,
                        size>=0?cursor.getLong(size):0L,date>=0?cursor.getLong(date):0L));
            }
        }
    }

    private void queryDocuments(ArrayList<Item> destination){
        Uri files=MediaStore.Files.getContentUri("external");
        String selection=MediaStore.Files.FileColumns.MEDIA_TYPE+"=0 AND "+
                MediaStore.MediaColumns.MIME_TYPE+" IS NOT NULL";
        try{queryCollection(destination,files,"document",selection);}catch(SecurityException ignored){}
        // The Downloads collection is a fallback for devices where the Files view
        // does not expose downloadable items; querying both unconditionally can
        // show the same physical file twice under different content URIs.
        if(destination.isEmpty()&&Build.VERSION.SDK_INT>=QCompat.API_29){
            Uri downloads=MediaStore.Downloads.EXTERNAL_CONTENT_URI;
            try{queryCollection(destination,downloads,"document",null);}catch(Exception ignored){}
        }
    }

    private void updateTabs(){
        String[] names={"Фото","Видео","Музыка","Файлы"};
        for(int i=0;i<tabs.getChildCount();i++){
            TextView chip=(TextView)tabs.getChildAt(i);
            boolean active=i==selectedTab;
            chip.setTextColor(active?Color.WHITE:muted);
            chip.setBackground(round(active?accent:panelLight,dp(18)));
        }
    }

    private final class ItemsAdapter extends BaseAdapter {
        @Override public int getCount(){return items.size();}
        @Override public Object getItem(int position){return items.get(position);}
        @Override public long getItemId(int position){return position;}
        @Override public View getView(int position,View convert,ViewGroup parent){
            Item item=items.get(position);
            if(selectedTab==TAB_PHOTOS||selectedTab==TAB_VIDEOS){
                FrameLayout tile=convert instanceof FrameLayout?(FrameLayout)convert:new FrameLayout(activity);
                tile.removeAllViews();tile.setBackground(round(panelLight,dp(10)));
                ImageView image=new ImageView(activity);image.setScaleType(ImageView.ScaleType.CENTER_CROP);
                tile.addView(image,new FrameLayout.LayoutParams(-1,dp(112)));
                TextView overlay=label(selectedTab==TAB_VIDEOS?"▶":"",12,true);overlay.setGravity(Gravity.CENTER);
                tile.addView(overlay,new FrameLayout.LayoutParams(-1,dp(112)));
                TextView check=label("",12,true);check.setGravity(Gravity.CENTER);
                FrameLayout.LayoutParams checkParams=new FrameLayout.LayoutParams(dp(26),dp(26),Gravity.TOP|Gravity.RIGHT);
                checkParams.setMargins(0,dp(5),dp(5),0);tile.addView(check,checkParams);
                boolean chosen=selectedItems.containsKey(item.uri.toString());
                check.setText(chosen?String.valueOf(selectionIndex(item)+1):"");
                check.setTextColor(Color.WHITE);
                check.setBackground(round(chosen?accent:0x66000000,dp(13)));
                image.setTag(item.uri.toString());
                final boolean videoTile=selectedTab==TAB_VIDEOS;
                THUMBNAILS.execute(()->{
                    Bitmap bitmap=null;
                    try{
                        if(Build.VERSION.SDK_INT>=29){
                            bitmap=activity.getContentResolver().loadThumbnail(item.uri,new android.util.Size(dp(180),dp(180)),null);
                        }else{
                            long mediaId=ContentUris.parseId(item.uri);
                            if(videoTile){
                                bitmap=MediaStore.Video.Thumbnails.getThumbnail(activity.getContentResolver(),mediaId,MediaStore.Video.Thumbnails.MINI_KIND,null);
                            }else{
                                bitmap=MediaStore.Images.Thumbnails.getThumbnail(activity.getContentResolver(),mediaId,MediaStore.Images.Thumbnails.MINI_KIND,null);
                            }
                        }
                    }catch(Exception ignored){}
                    final Bitmap result=bitmap;
                    if (result == null) return;
                    try {
                        activity.runOnUiThread(() -> {
                            boolean usable = !activity.isFinishing() && !activity.isDestroyed()
                                    && item.uri.toString().equals(image.getTag());
                            if (usable) {
                                image.setImageBitmap(result);
                            } else if (!result.isRecycled()) {
                                // A recycled grid cell or dismissed picker must not retain
                                // a thumbnail that can no longer be displayed.
                                result.recycle();
                            }
                        });
                    } catch (RuntimeException activityUnavailable) {
                        if (!result.isRecycled()) result.recycle();
                    }
                });
                tile.setOnClickListener(v->toggleSelection(item));return tile;
            }
            LinearLayout row=convert instanceof LinearLayout?(LinearLayout)convert:new LinearLayout(activity);
            row.removeAllViews();row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(9),dp(7),dp(7),dp(7));
            row.setBackground(round(panelLight,dp(10)));
            TextView icon=label(selectedTab==TAB_MUSIC?"♫":"▤",22,true);icon.setGravity(Gravity.CENTER);
            row.addView(icon,new LinearLayout.LayoutParams(dp(42),dp(48)));
            LinearLayout details=new LinearLayout(activity);details.setOrientation(LinearLayout.VERTICAL);
            TextView name=label(item.name,14,true);name.setMaxLines(1);name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            details.addView(name);details.addView(label(formatSize(item.size)+" · "+item.mime,11,false));
            LinearLayout.LayoutParams detailParams=new LinearLayout.LayoutParams(0,-2,1);detailParams.leftMargin=dp(8);row.addView(details,detailParams);
            TextView choose=label("›",24,true);choose.setGravity(Gravity.CENTER);row.addView(choose,new LinearLayout.LayoutParams(dp(30),dp(42)));
            row.setOnClickListener(v->select(item));return row;
        }
    }

    private void toggleSelection(Item item){
        if(singleSelection){
            selectedItems.clear();
            selectedItems.put(item.uri.toString(),item);
            if(dialog!=null&&dialog.isShowing())dialog.dismiss();
            if(callback!=null)callback.onSelected(item.uri,item.kind,item.mime,item.name);
            return;
        }
        if(selectedTab!=TAB_PHOTOS&&selectedTab!=TAB_VIDEOS){select(item);return;}
        String key=item.uri.toString();
        if(selectedItems.containsKey(key))selectedItems.remove(key);
        else selectedItems.put(key,item);
        updateSelectionAction();
        if(grid.getAdapter()!=null)((BaseAdapter)grid.getAdapter()).notifyDataSetChanged();
    }

    private int selectionIndex(Item item){
        int index=0;
        for(Item selected:selectedItems.values()){
            if(selected.uri.equals(item.uri))return index;
            index++;
        }
        return -1;
    }

    private void updateSelectionAction(){
        if(sendSelected==null)return;
        int count=selectedItems.size();
        sendSelected.setVisibility(count>0?View.VISIBLE:View.GONE);
        sendSelected.setText("Отправить ("+count+")");
    }

    private void select(Item item){
        if(callback!=null)callback.onSelected(item.uri,filterKind.isEmpty()?item.kind:filterKind,item.mime,item.name);
        if(dialog!=null)dialog.dismiss();
    }

    private TextView label(String value,int size,boolean bold){
        TextView view=new TextView(activity);view.setText(value);view.setTextColor(text);view.setTextSize(size);
        view.setIncludeFontPadding(false);if(bold)view.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        return view;
    }
    private GradientDrawable round(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(radius);return d;}
    private int dp(float value){return Math.round(value*activity.getResources().getDisplayMetrics().density);}
    private static String formatSize(long size){
        if(size<=0)return "Размер неизвестен";if(size<1024)return size+" Б";
        if(size<1024*1024)return String.format(Locale.US,"%.0f КБ",size/1024f);
        return String.format(Locale.US,"%.1f МБ",size/(1024f*1024f));
    }
    private static final class QCompat {static final int API_29=29;}
}
