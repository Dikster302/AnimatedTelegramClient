package com.dikster.specialgram;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Native in-chat search field with result counter and previous/next controls. */
public final class NativeMessageSearchBarView extends LinearLayout {
    public interface Listener {
        void onQuery(String value);
        void onPrevious();
        void onNext();
        void onClose();
    }
    private final EditText input;
    private final TextView counter, previous, next, close;
    private Listener listener;
    private boolean changing;
    private int textColor, mutedColor, accentColor, panelColor;

    public NativeMessageSearchBarView(Context context,String query,int index,int total,
                                      int text,int muted,int accent,int panel,Listener listener) {
        super(context);
        setOrientation(HORIZONTAL);setGravity(Gravity.CENTER_VERTICAL);
        setPadding(dp(8),dp(5),dp(6),dp(5));
        input=new EditText(context);input.setSingleLine(true);input.setTextSize(14);input.setIncludeFontPadding(false);input.setTextColor(text);input.setHintTextColor(muted);input.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        input.setPadding(dp(12),dp(7),dp(12),dp(7));input.setHint("Поиск в переписке");
        input.setContentDescription("Поиск по сообщениям в чате");
        GradientDrawable bg=new GradientDrawable();bg.setColor(panel);bg.setCornerRadius(dp(18));
        input.setBackground(bg);
        addView(input,new LayoutParams(0,dp(44),1f));
        counter=text(context," ",muted,11);addView(counter,new LayoutParams(LayoutParams.WRAP_CONTENT,LayoutParams.WRAP_CONTENT));
        previous=text(context,"↑",text,20);previous.setGravity(Gravity.CENTER);previous.setContentDescription("Предыдущий результат");previous.setBackground(SpecialgramUi.ripple(context,0x2233B5E5,Color.TRANSPARENT,20f));SpecialgramUi.ensureTouchTarget(previous,44);
        addView(previous,new LayoutParams(dp(44),dp(44)));
        next=text(context,"↓",text,20);next.setGravity(Gravity.CENTER);next.setContentDescription("Следующий результат");next.setBackground(SpecialgramUi.ripple(context,0x2233B5E5,Color.TRANSPARENT,20f));SpecialgramUi.ensureTouchTarget(next,44);
        addView(next,new LayoutParams(dp(44),dp(44)));
        close=text(context,"✕",text,17);close.setGravity(Gravity.CENTER);close.setContentDescription("Закрыть поиск");close.setBackground(SpecialgramUi.ripple(context,0x2233B5E5,Color.TRANSPARENT,20f));SpecialgramUi.ensureTouchTarget(close,44);
        addView(close,new LayoutParams(dp(44),dp(44)));
        input.addTextChangedListener(new TextWatcher(){
            @Override public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            @Override public void onTextChanged(CharSequence s,int start,int before,int count){
                if(!changing&&NativeMessageSearchBarView.this.listener!=null)
                    NativeMessageSearchBarView.this.listener.onQuery(s==null?"":s.toString());
            }
            @Override public void afterTextChanged(Editable e){}
        });
        previous.setOnClickListener(v->{if(this.listener!=null)this.listener.onPrevious();});
        next.setOnClickListener(v->{if(this.listener!=null)this.listener.onNext();});
        close.setOnClickListener(v->{if(this.listener!=null)this.listener.onClose();});
        input.setOnEditorActionListener((view,actionId,event)->{
            boolean submit=actionId==android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH
                    ||(event!=null&&event.getKeyCode()==android.view.KeyEvent.KEYCODE_ENTER
                    &&event.getAction()==android.view.KeyEvent.ACTION_UP);
            if(!submit)return false;
            android.view.inputmethod.InputMethodManager manager=
                    (android.view.inputmethod.InputMethodManager)getContext()
                    .getSystemService(Context.INPUT_METHOD_SERVICE);
            if(manager!=null)manager.hideSoftInputFromWindow(input.getWindowToken(),0);
            input.clearFocus();
            return true;
        });
        update(query,index,total,text,muted,accent,panel,listener);
    }

    public void update(String query,int index,int total,int text,int muted,int accent,int panel,Listener callback){
        listener=callback;textColor=text;mutedColor=muted;accentColor=accent;panelColor=panel;
        input.setTextColor(textColor);input.setHintTextColor(mutedColor);
        GradientDrawable inputBackground=new GradientDrawable();inputBackground.setColor(panelColor);inputBackground.setCornerRadius(dp(18));input.setBackground(inputBackground);
        previous.setTextColor(textColor);next.setTextColor(textColor);close.setTextColor(textColor);
        counter.setTextColor(mutedColor);
        if(!query.equals(input.getText().toString())){
            changing=true;input.setText(query);input.setSelection(input.length());changing=false;
        }
        int safeTotal=Math.max(0,total);
        int safeIndex=safeTotal==0?0:Math.max(0,Math.min(index,safeTotal-1));
        counter.setText(query.trim().isEmpty()?" ":(safeTotal==0?"0/0":(safeIndex+1)+"/"+safeTotal));
        counter.setContentDescription(safeTotal==0?"Нет результатов поиска":
                "Результат "+(safeIndex+1)+" из "+safeTotal);
        // Navigation wraps in the screen controller, so keep both arrows
        // available whenever there is more than one matching message.
        boolean canNavigate=safeTotal>1;
        boolean canGoPrevious=canNavigate;
        boolean canGoNext=canNavigate;
        previous.setEnabled(canGoPrevious);next.setEnabled(canGoNext);
        previous.setAlpha(canGoPrevious?1f:0.35f);next.setAlpha(canGoNext?1f:0.35f);
    }

    /** Focus the query field when in-chat search is opened from the header. */
    public void focusSearch(){
        input.requestFocus();
        input.setSelection(input.length());
        input.post(()->{
            if(!input.isAttachedToWindow())return;
            input.requestFocus();
            android.view.inputmethod.InputMethodManager manager=
                    (android.view.inputmethod.InputMethodManager)getContext()
                    .getSystemService(Context.INPUT_METHOD_SERVICE);
            if(manager!=null)manager.showSoftInput(input,
                    android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
        });
    }

    private TextView text(Context c,String value,int color,int size){
        TextView v=new TextView(c);v.setText(value);v.setTextColor(color);v.setTextSize(size);
        v.setIncludeFontPadding(false);return v;
    }
    private int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}
}
