package com.dikster.specialgram;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Telegram-style selector for the six persistent Specialgram video-note display shapes. */
public final class NativeVideoShapePickerDialog {
    public interface Listener { void onSelect(String shape); }
    private static final String[] SHAPES={"circle","square","rounded","heart","star","hexagon"};
    private static final String[] LABELS={"Круг","Квадрат","Скруглённый квадрат","Сердце","Звезда","Шестиугольник"};
    private NativeVideoShapePickerDialog() { }

    public static void show(Context context,String selected,int panelColor,int surfaceColor,
                            int textColor,int mutedColor,int accentColor,Listener listener) {
        int checked=0;
        for(int i=0;i<SHAPES.length;i++)if(SHAPES[i].equals(selected)){checked=i;break;}
        Dialog dialog=new Dialog(context);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout sheet=new LinearLayout(context);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setPadding(dp(context,20),dp(context,16),dp(context,20),dp(context,18));
        sheet.setBackground(round(panelColor,dp(context,22)));

        TextView title=label(context,"Оформление видеокружков",textColor,19,true);
        sheet.addView(title,new LinearLayout.LayoutParams(-1,dp(context,34)));
        TextView subtitle=label(context,"Выберите стиль предпросмотра для сообщений Specialgram",mutedColor,13,false);
        LinearLayout.LayoutParams sub=new LinearLayout.LayoutParams(-1,dp(context,34));
        sheet.addView(subtitle,sub);

        LinearLayout grid=new LinearLayout(context);
        grid.setOrientation(LinearLayout.VERTICAL);
        for(int rowIndex=0;rowIndex<3;rowIndex++){
            LinearLayout row=new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for(int col=0;col<2;col++){
                final int index=rowIndex*2+col;
                LinearLayout card=new LinearLayout(context);
                card.setOrientation(LinearLayout.VERTICAL);
                card.setGravity(Gravity.CENTER);
                card.setPadding(dp(context,8),dp(context,8),dp(context,8),dp(context,7));
                GradientDrawable cardBg=round(surfaceColor,dp(context,15));
                if(index==checked)cardBg.setStroke(dp(context,2),accentColor);
                else cardBg.setStroke(dp(context,1),0x22666666);
                card.setBackground(cardBg);
                card.setFocusable(true);card.setClickable(true);
                ShapePreviewView preview=new ShapePreviewView(context,SHAPES[index],accentColor);
                preview.setContentDescription("Предпросмотр: "+LABELS[index]);
                card.addView(preview,new LinearLayout.LayoutParams(dp(context,76),dp(context,70)));
                TextView name=label(context,LABELS[index],textColor,13,index==checked);
                name.setGravity(Gravity.CENTER);
                card.addView(name,new LinearLayout.LayoutParams(-1,dp(context,28)));
                TextView state=label(context,index==checked?"✓ Выбрано":"Выбрать",
                        index==checked?accentColor:mutedColor,11,true);
                state.setGravity(Gravity.CENTER);
                card.addView(state,new LinearLayout.LayoutParams(-1,dp(context,20)));
                LinearLayout.LayoutParams cardParams=new LinearLayout.LayoutParams(0,dp(context,126),1f);
                cardParams.setMargins(dp(context,3),dp(context,3),dp(context,3),dp(context,3));
                row.addView(card,cardParams);
                card.setContentDescription(LABELS[index]+(index==checked?", выбрано":", выбрать"));
                card.setOnClickListener(v->{
                    if(listener!=null)listener.onSelect(SHAPES[index]);
                    dialog.dismiss();
                });
            }
            grid.addView(row,new LinearLayout.LayoutParams(-1,dp(context,132)));
        }
        sheet.addView(grid,new LinearLayout.LayoutParams(-1,dp(context,396)));

        TextView cancel=label(context,"Отмена",accentColor,15,true);
        cancel.setGravity(Gravity.CENTER);
        cancel.setBackground(SpecialgramUi.ripple(context,0x2233B5E5,surfaceColor,dp(context,13)));
        LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-1,dp(context,48));
        cp.topMargin=dp(context,5);
        sheet.addView(cancel,cp);
        cancel.setOnClickListener(v->dialog.dismiss());

        dialog.setContentView(sheet);
        Window window=dialog.getWindow();
        if(window!=null){
            window.setBackgroundDrawableResource(android.R.color.transparent);
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams params=window.getAttributes();
            params.width=WindowManager.LayoutParams.MATCH_PARENT;
            params.height=WindowManager.LayoutParams.WRAP_CONTENT;
            params.gravity=Gravity.BOTTOM;
            params.dimAmount=.38f;
            window.setAttributes(params);
        }
        dialog.show();
        if(window!=null)window.setLayout(WindowManager.LayoutParams.MATCH_PARENT,WindowManager.LayoutParams.WRAP_CONTENT);
        com.dikster.specialgram.anim.SpecialgramAnimations.animateDialogIn(sheet);
    }

    private static final class ShapePreviewView extends View {
        private final String shape;
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path=new Path();
        private final int color;
        ShapePreviewView(Context context,String shape,int color){super(context);this.shape=shape;this.color=color;}
        @Override protected void onDraw(Canvas canvas){
            super.onDraw(canvas);
            float d=getResources().getDisplayMetrics().density;
            float cx=getWidth()/2f,cy=getHeight()/2f,size=dp(14);
            path.reset();
            switch(shape){
                case "square": path.addRect(cx-size,cy-size,cx+size,cy+size,Path.Direction.CW);break;
                case "rounded": path.addRoundRect(cx-size,cy-size,cx+size,cy+size,dp(6),dp(6),Path.Direction.CW);break;
                case "heart":
                    path.moveTo(cx,cy+size);
                    path.cubicTo(cx-size*1.35f,cy+size*.12f,cx-size*1.15f,cy-size*.9f,cx-size*.42f,cy-size*.9f);
                    path.cubicTo(cx-size*.12f,cy-size*.9f,cx,cy-size*.62f,cx,cy-size*.48f);
                    path.cubicTo(cx,cy-size*.62f,cx+size*.12f,cy-size*.9f,cx+size*.42f,cy-size*.9f);
                    path.cubicTo(cx+size*1.15f,cy-size*.9f,cx+size*1.35f,cy+size*.12f,cx,cy+size);
                    path.close();break;
                case "star":
                    for(int i=0;i<10;i++){
                        double angle=-Math.PI/2d+Math.PI/5d*i;
                        float radius=size*(i%2==0?1f:.46f);
                        float x=cx+(float)Math.cos(angle)*radius,y=cy+(float)Math.sin(angle)*radius;
                        if(i==0)path.moveTo(x,y);else path.lineTo(x,y);
                    }
                    path.close();break;
                case "hexagon":
                    for(int i=0;i<6;i++){
                        double angle=-Math.PI/2d+Math.PI/3d*i;
                        float x=cx+(float)Math.cos(angle)*size,y=cy+(float)Math.sin(angle)*size;
                        if(i==0)path.moveTo(x,y);else path.lineTo(x,y);
                    }
                    path.close();break;
                default: path.addCircle(cx,cy,size,Path.Direction.CW);
            }
            paint.setColor(color);paint.setStyle(Paint.Style.FILL);canvas.drawPath(path,paint);
            paint.setColor(Color.WHITE);paint.setAlpha(220);
            Path play=new Path();play.moveTo(cx-dp(3),cy-dp(5));play.lineTo(cx+dp(5),cy);play.lineTo(cx-dp(3),cy+dp(5));play.close();
            canvas.drawPath(play,paint);
        }
        private float dp(float value){return value*getResources().getDisplayMetrics().density;}
    }

    private static TextView label(Context context,String text,int color,int size,boolean bold){
        TextView view=new TextView(context);view.setText(text);view.setTextColor(color);view.setTextSize(size);
        view.setIncludeFontPadding(false);
        if(bold)view.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));return view;
    }
    private static GradientDrawable round(int color,int radius){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(radius);return d;
    }
    private static int dp(Context context,int value){
        return Math.round(value*context.getResources().getDisplayMetrics().density);
    }
}
