package com.dikster.specialgram;

import android.app.Activity;
import android.app.Dialog;
import android.content.ContentUris;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.provider.ContactsContract;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class NativeContactPickerDialog {
    public interface Callback { void onSelected(Uri contactUri); }
    private static final ExecutorService QUERY=Executors.newSingleThreadExecutor();
    private final Activity activity;
    private final int panel,text,muted,accent;
    private final Callback callback;
    private final ArrayList<Contact> all=new ArrayList<>(),visible=new ArrayList<>();
    private Dialog dialog;
    private ListView list;
    private TextView empty;
    private EditText search;

    private static final class Contact {
        final Uri uri; final String name,phone;
        Contact(Uri uri,String name,String phone){this.uri=uri;this.name=name;this.phone=phone==null?"":phone;}
    }

    private NativeContactPickerDialog(Activity a,int panel,int text,int muted,int accent,Callback callback){
        this.activity=a;this.panel=panel;this.text=text;this.muted=muted;this.accent=accent;this.callback=callback;
    }

    public static void show(Activity activity,int panel,int text,int muted,int accent,Callback callback){
        if(activity==null||activity.isFinishing()||activity.isDestroyed()||callback==null)return;
        new NativeContactPickerDialog(activity,panel,text,muted,accent,callback).open();
    }

    private void open(){
        dialog=new Dialog(activity);dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout root=new LinearLayout(activity);root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16),dp(14),dp(16),dp(12));root.setBackground(round(panel,dp(22)));
        LinearLayout header=new LinearLayout(activity);header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title=label("Выбрать контакт",19,true);
        header.addView(title,new LinearLayout.LayoutParams(0,dp(42),1));
        TextView close=label("✕",20,false);close.setGravity(Gravity.CENTER);
        header.addView(close,new LinearLayout.LayoutParams(dp(40),dp(42)));
        close.setOnClickListener(v->dialog.dismiss());root.addView(header);
        search=new EditText(activity);search.setSingleLine(true);search.setTextColor(text);
        search.setHintTextColor(muted);search.setHint("Поиск контакта");
        search.setTextSize(15);search.setPadding(dp(12),0,dp(12),0);
        search.setBackground(round(0x223A4652,dp(12)));
        LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(-1,dp(46));sp.topMargin=dp(8);sp.bottomMargin=dp(8);
        root.addView(search,sp);
        list=new ListView(activity);list.setDivider(null);list.setDividerHeight(dp(5));
        list.setSelector(android.R.color.transparent);root.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        empty=label("Загружаем контакты…",14,false);empty.setGravity(Gravity.CENTER);
        root.addView(empty,new LinearLayout.LayoutParams(-1,dp(72)));
        dialog.setContentView(root);dialog.setCancelable(true);
        Window window=dialog.getWindow();if(window!=null)window.setBackgroundDrawableResource(android.R.color.transparent);
        dialog.show();
        if(window!=null){window.setBackgroundDrawableResource(android.R.color.transparent);
            window.setLayout(WindowManager.LayoutParams.MATCH_PARENT,Math.min(activity.getResources().getDisplayMetrics().heightPixels-dp(72),dp(620)));
            window.setGravity(Gravity.BOTTOM);window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams p=window.getAttributes();p.dimAmount=.42f;window.setAttributes(p);}
        search.addTextChangedListener(new android.text.TextWatcher(){
            @Override public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            @Override public void onTextChanged(CharSequence s,int start,int before,int count){filter(s.toString());}
            @Override public void afterTextChanged(android.text.Editable e){}
        });
        list.setOnItemClickListener((parent,view,position,id)->{
            Contact selected=visible.get(position);
            if(callback!=null)callback.onSelected(selected.uri);
            dialog.dismiss();
        });
        load();
    }

    private void load(){
        QUERY.execute(()->{
            ArrayList<Contact> result=new ArrayList<>();
            try(Cursor c=activity.getContentResolver().query(ContactsContract.Contacts.CONTENT_URI,
                    new String[]{ContactsContract.Contacts._ID,ContactsContract.Contacts.DISPLAY_NAME,
                            ContactsContract.Contacts.HAS_PHONE_NUMBER},
                    ContactsContract.Contacts.HAS_PHONE_NUMBER+"=1",null,
                    ContactsContract.Contacts.DISPLAY_NAME+" COLLATE NOCASE ASC")){
                if(c!=null)while(c.moveToNext()){
                    long id=c.getLong(0);String name=c.getString(1);
                    if(name==null||name.trim().isEmpty())name="Без имени";
                    String phone="";
                    try(Cursor phones=activity.getContentResolver().query(
                            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                            new String[]{ContactsContract.CommonDataKinds.Phone.NUMBER},
                            ContactsContract.CommonDataKinds.Phone.CONTACT_ID+"=?",
                            new String[]{String.valueOf(id)},
                            ContactsContract.CommonDataKinds.Phone.IS_PRIMARY+" DESC, "+ContactsContract.CommonDataKinds.Phone._ID+" ASC")){
                        if(phones!=null&&phones.moveToFirst())phone=phones.getString(0);
                    }
                    result.add(new Contact(ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI,id),name,phone));
                }
            }catch(SecurityException denied){
                activity.runOnUiThread(()->{if(dialog!=null&&dialog.isShowing())empty.setText("Нет разрешения на чтение контактов");});
                return;
            }catch(Exception error){
                activity.runOnUiThread(()->{if(dialog!=null&&dialog.isShowing())empty.setText("Не удалось загрузить контакты");});
                return;
            }
            activity.runOnUiThread(()->{
                if(dialog==null||!dialog.isShowing())return;
                all.clear();all.addAll(result);filter(search.getText().toString());
            });
        });
    }

    private void filter(String query){
        String q=query==null?"":query.trim().toLowerCase(Locale.ROOT);
        visible.clear();
        for(Contact contact:all)if(q.isEmpty()||contact.name.toLowerCase(Locale.ROOT).contains(q)
                ||contact.phone.toLowerCase(Locale.ROOT).contains(q))visible.add(contact);
        list.setAdapter(new ContactAdapter());
        empty.setVisibility(visible.isEmpty()?View.VISIBLE:View.GONE);
        if(visible.isEmpty())empty.setText(all.isEmpty()?"Контактов с номерами не найдено":"Ничего не найдено");
    }

    private final class ContactAdapter extends BaseAdapter {
        @Override public int getCount(){return visible.size();}
        @Override public Object getItem(int position){return visible.get(position);}
        @Override public long getItemId(int position){return position;}
        @Override public View getView(int position,View convert,android.view.ViewGroup parent){
            LinearLayout row=convert instanceof LinearLayout?(LinearLayout)convert:new LinearLayout(activity);
            row.removeAllViews();row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(10),dp(7),dp(10),dp(7));
            row.setBackground(round(0x1AFFFFFF,dp(12)));
            TextView avatar=label(initials(visible.get(position).name),14,true);avatar.setGravity(Gravity.CENTER);
            avatar.setTextColor(Color.WHITE);avatar.setBackground(round(accent,dp(24)));
            row.addView(avatar,new LinearLayout.LayoutParams(dp(42),dp(42)));
            LinearLayout details=new LinearLayout(activity);details.setOrientation(LinearLayout.VERTICAL);
            TextView name=label(visible.get(position).name,15,true);details.addView(name);
            if(!visible.get(position).phone.isEmpty()){
                TextView phone=label(visible.get(position).phone,12,false);phone.setTextColor(muted);phone.setPadding(0,dp(4),0,0);details.addView(phone);
            }
            LinearLayout.LayoutParams np=new LinearLayout.LayoutParams(0,-2,1);np.leftMargin=dp(12);row.addView(details,np);
            TextView arrow=label("›",24,false);arrow.setTextColor(muted);row.addView(arrow);
            return row;
        }
    }

    private static String initials(String name){
        String[] parts=name.trim().split("\\s+");
        if(parts.length==0)return "•";
        String value=parts[0].substring(0,1);
        if(parts.length>1)value+=parts[parts.length-1].substring(0,1);
        return value.toUpperCase(Locale.ROOT);
    }
    private TextView label(String value,int size,boolean bold){
        TextView v=new TextView(activity);v.setText(value);v.setTextColor(text);v.setTextSize(size);v.setIncludeFontPadding(false);
        if(bold)v.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));return v;
    }
    private GradientDrawable round(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(radius);return d;}
    private int dp(int value){return Math.round(value*activity.getResources().getDisplayMetrics().density);}
}
