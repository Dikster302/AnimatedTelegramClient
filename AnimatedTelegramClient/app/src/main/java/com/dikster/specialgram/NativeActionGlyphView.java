package com.dikster.specialgram;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/** Font-independent outline glyphs for frequently used message actions. */
public final class NativeActionGlyphView extends View {
    public static final int COMPOSE=0;
    public static final int PHONE=1;
    public static final int DOCUMENT=2;
    public static final int SEARCH=3;
    public static final int HISTORY=4;
    public static final int TIMER=5;
    public static final int CHECK=6;
    public static final int PERSON=7;
    public static final int GROUP=8;
    public static final int ARCHIVE=9;
    public static final int STAR=10;
    public static final int SUN=11;
    public static final int MOON=12;
    public static final int SPARKLE=13;
    public static final int SETTINGS=14;
    public static final int QR=15;

    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path=new Path();
    private final RectF rect=new RectF();
    private int kind;
    private int color;

    public NativeActionGlyphView(Context context,int kind,int color){
        super(context);
        this.kind=kind;
        this.color=color;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    public void setColor(int value){color=value;invalidate();}

    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);
        float d=getResources().getDisplayMetrics().density;
        float cx=getWidth()/2f,cy=getHeight()/2f;
        paint.setColor(color);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2f*d);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        if(kind==COMPOSE){
            path.reset();
            path.moveTo(cx-7*d,cy+7*d);
            path.lineTo(cx-5*d,cy+1*d);
            path.lineTo(cx+4*d,cy-8*d);
            path.lineTo(cx+8*d,cy-4*d);
            path.lineTo(cx-1*d,cy+5*d);
            path.close();
            canvas.drawPath(path,paint);
            canvas.drawLine(cx+3*d,cy-7*d,cx+7*d,cy-3*d,paint);
            canvas.drawLine(cx-7*d,cy+7*d,cx-1*d,cy+5*d,paint);
        }else if(kind==PHONE){
            path.reset();
            path.moveTo(cx-8*d,cy-10*d);
            path.cubicTo(cx-11*d,cy-9*d,cx-9*d,cy-1*d,cx-4*d,cy+5*d);
            path.cubicTo(cx+1*d,cy+10*d,cx+9*d,cy+11*d,cx+10*d,cy+7*d);
            path.lineTo(cx+6*d,cy+3*d);
            path.cubicTo(cx+4*d,cy+2*d,cx+3*d,cy+5*d,cx+1*d,cy+4*d);
            path.cubicTo(cx-2*d,cy+2*d,cx-4*d,cy-1*d,cx-4*d,cy-3*d);
            path.cubicTo(cx-4*d,cy-5*d,cx-1*d,cy-5*d,cx-2*d,cy-7*d);
            path.close();
            canvas.drawPath(path,paint);
        }else if(kind==DOCUMENT){
            rect.set(cx-7*d,cy-10*d,cx+5*d,cy+10*d);
            canvas.drawRoundRect(rect,1.5f*d,1.5f*d,paint);
            path.reset();
            path.moveTo(cx+1*d,cy-10*d);
            path.lineTo(cx+1*d,cy-5*d);
            path.lineTo(cx+5*d,cy-5*d);
            canvas.drawPath(path,paint);
            canvas.drawLine(cx-4*d,cy,cx+2*d,cy,paint);
            canvas.drawLine(cx-4*d,cy+4*d,cx+2*d,cy+4*d,paint);
        }else if(kind==SEARCH){
            canvas.drawCircle(cx-2*d,cy-2*d,6*d,paint);
            canvas.drawLine(cx+2*d,cy+2*d,cx+8*d,cy+8*d,paint);
        }else if(kind==HISTORY){
            rect.set(cx-8*d,cy-9*d,cx+8*d,cy+9*d);
            canvas.drawRoundRect(rect,2*d,2*d,paint);
            canvas.drawLine(cx-4*d,cy-4*d,cx+4*d,cy-4*d,paint);
            canvas.drawLine(cx-4*d,cy,cx+4*d,cy,paint);
            canvas.drawLine(cx-4*d,cy+4*d,cx+2*d,cy+4*d,paint);
        }else if(kind==TIMER){
            canvas.drawCircle(cx,cy+1*d,8*d,paint);
            canvas.drawLine(cx,cy-11*d,cx,cy-8*d,paint);
            canvas.drawLine(cx-4*d,cy-11*d,cx+4*d,cy-11*d,paint);
            canvas.drawLine(cx,cy+1*d,cx+4*d,cy-3*d,paint);
        }else if(kind==CHECK){
            canvas.drawLine(cx-8*d,cy,cx-2*d,cy+6*d,paint);
            canvas.drawLine(cx-2*d,cy+6*d,cx+9*d,cy-7*d,paint);
        }else if(kind==PERSON||kind==GROUP){
            canvas.drawCircle(cx,cy-5*d,4*d,paint);
            rect.set(cx-8*d,cy+1*d,cx+8*d,cy+12*d);
            canvas.drawArc(rect,190,160,false,paint);
            if(kind==GROUP){
                canvas.drawCircle(cx-9*d,cy-3*d,3*d,paint);
                canvas.drawCircle(cx+9*d,cy-3*d,3*d,paint);
                rect.set(cx-13*d,cy+3*d,cx-5*d,cy+11*d);
                canvas.drawArc(rect,195,145,false,paint);
                rect.set(cx+5*d,cy+3*d,cx+13*d,cy+11*d);
                canvas.drawArc(rect,200,145,false,paint);
            }
        }else if(kind==ARCHIVE){
            rect.set(cx-10*d,cy-7*d,cx+10*d,cy+9*d);
            canvas.drawRoundRect(rect,2*d,2*d,paint);
            canvas.drawLine(cx-11*d,cy-9*d,cx+11*d,cy-9*d,paint);
            canvas.drawLine(cx-4*d,cy-2*d,cx+4*d,cy-2*d,paint);
            canvas.drawLine(cx-4*d,cy+2*d,cx+4*d,cy+2*d,paint);
        }else if(kind==STAR){
            path.reset();
            for(int i=0;i<10;i++){
                double angle=-Math.PI/2+i*Math.PI/5;
                float radius=(i%2==0?10:4.5f)*d;
                float x=cx+(float)Math.cos(angle)*radius;
                float y=cy+(float)Math.sin(angle)*radius;
                if(i==0)path.moveTo(x,y);else path.lineTo(x,y);
            }
            path.close();canvas.drawPath(path,paint);
        }else if(kind==SUN||kind==MOON){
            canvas.drawCircle(cx,cy,6*d,paint);
            if(kind==SUN){
                for(int i=0;i<8;i++){
                    double angle=Math.PI*i/4;
                    canvas.drawLine(cx+(float)Math.cos(angle)*9*d,cy+(float)Math.sin(angle)*9*d,
                            cx+(float)Math.cos(angle)*12*d,cy+(float)Math.sin(angle)*12*d,paint);
                }
            }else{
                path.reset();
                path.moveTo(cx+4*d,cy-9*d);
                path.cubicTo(cx-7*d,cy-7*d,cx-7*d,cy+7*d,cx+4*d,cy+9*d);
                path.cubicTo(cx-1*d,cy+2*d,cx-1*d,cy-2*d,cx+4*d,cy-9*d);
                canvas.drawPath(path,paint);
            }
        }else if(kind==SPARKLE){
            canvas.drawLine(cx,cy-10*d,cx,cy+10*d,paint);
            canvas.drawLine(cx-10*d,cy,cx+10*d,cy,paint);
            canvas.drawLine(cx-7*d,cy-7*d,cx+7*d,cy+7*d,paint);
            canvas.drawLine(cx-7*d,cy+7*d,cx+7*d,cy-7*d,paint);
        }else if(kind==SETTINGS){
            canvas.drawCircle(cx,cy,5*d,paint);
            canvas.drawCircle(cx,cy,2*d,paint);
            for(int i=0;i<8;i++){
                double angle=Math.PI*i/4.0;
                canvas.drawLine(cx+(float)Math.cos(angle)*7*d,cy+(float)Math.sin(angle)*7*d,
                        cx+(float)Math.cos(angle)*10*d,cy+(float)Math.sin(angle)*10*d,paint);
            }
        }else if(kind==QR){
            float outer=6.2f*d,inner=2.7f*d;
            float[][] corners={{-6.5f,-6.5f},{6.5f,-6.5f},{-6.5f,6.5f}};
            for(float[] corner:corners){
                float x=cx+corner[0]*d,y=cy+corner[1]*d;
                rect.set(x-outer,y-outer,x+outer,y+outer);
                canvas.drawRoundRect(rect,1.1f*d,1.1f*d,paint);
                rect.set(x-inner,y-inner,x+inner,y+inner);
                canvas.drawRect(rect,paint);
            }
            canvas.drawRect(cx+4*d,cy+3*d,cx+6*d,cy+5*d,paint);
            canvas.drawRect(cx+7*d,cy+6*d,cx+9*d,cy+8*d,paint);
            canvas.drawRect(cx+3*d,cy+8*d,cx+5*d,cy+10*d,paint);
        }
        paint.setStyle(Paint.Style.FILL);
    }
}
