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
        }
        paint.setStyle(Paint.Style.FILL);
    }
}
